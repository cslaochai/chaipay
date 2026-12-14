package com.chaipay.settlement.split.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.settlement.split.dto.SplitRuleDTO;
import com.chaipay.settlement.split.entity.SplitReceiver;
import com.chaipay.settlement.split.entity.SplitRecord;
import com.chaipay.settlement.split.entity.SplitRule;
import com.chaipay.settlement.split.entity.SplitSettlement;
import com.chaipay.settlement.split.repository.SplitReceiverRepository;
import com.chaipay.settlement.split.repository.SplitRecordRepository;
import com.chaipay.settlement.split.repository.SplitRuleRepository;
import com.chaipay.settlement.split.repository.SplitSettlementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 分账：支付成功后按商户规则把金额拆给平台/供应商/代理。
 *
 * <p>金额全部按分计算，比例用万分比避免浮点误差；接收方合计不能超过基数，
 * 剩下的余额算商户自留，不再单独生成一条记录。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SplitService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final SplitRuleRepository rules;
    private final SplitReceiverRepository receivers;
    private final SplitRecordRepository records;
    private final SplitSettlementRepository settlements;
    private final JdbcTemplate jdbc;

    /** 建规则（含接收方），同商户新规则会自动关掉旧规则。 */
    @Transactional
    public SplitRule createRule(SplitRuleDTO dto) {
        if (dto.getMerchantNo() == null || dto.getMerchantNo().isBlank()) {
            throw new BizException("商户号不能为空");
        }
        if (dto.getReceivers() == null || dto.getReceivers().isEmpty()) {
            throw new BizException("至少需要一个分账接收方");
        }
        int totalBp = dto.getReceivers().stream().mapToInt(r -> r.getRatioBp() == null ? 0 : r.getRatioBp()).sum();
        if (totalBp > 10000) {
            throw new BizException("接收方比例合计超过 100%：" + totalBp / 100.0 + "%");
        }
        rules.findActiveByMerchant(dto.getMerchantNo()).ifPresent(old -> {
            old.setStatus("CLOSED");
            rules.updateById(old);
        });
        SplitRule rule = new SplitRule();
        rule.setRuleNo(no("SR"));
        rule.setMerchantNo(dto.getMerchantNo());
        rule.setRuleName(dto.getRuleName() == null || dto.getRuleName().isBlank() ? "默认分账规则" : dto.getRuleName());
        rule.setBasis("NET".equalsIgnoreCase(dto.getBasis()) ? "NET" : "GROSS");
        rule.setStatus("ACTIVE");
        rules.insert(rule);
        int sort = 1;
        for (SplitRuleDTO.Receiver r : dto.getReceivers()) {
            SplitReceiver sr = new SplitReceiver();
            sr.setRuleNo(rule.getRuleNo());
            sr.setReceiverNo(r.getReceiverNo() == null || r.getReceiverNo().isBlank()
                    ? "RV" + (sort) : r.getReceiverNo());
            sr.setReceiverName(r.getReceiverName() == null || r.getReceiverName().isBlank()
                    ? "接收方" + sort : r.getReceiverName());
            sr.setReceiverType(r.getReceiverType() == null ? "SUPPLIER" : r.getReceiverType());
            sr.setSettleAccountNo(r.getSettleAccountNo());
            sr.setRatioBp(r.getRatioBp() == null ? 0 : r.getRatioBp());
            sr.setFixedMinor(r.getFixedMinor() == null ? 0L : r.getFixedMinor());
            sr.setSortNo(r.getSortNo() == null ? sort : r.getSortNo());
            receivers.insert(sr);
            sort++;
        }
        return rule;
    }

    /** 规则列表。 */
    public List<SplitRule> listRules(int limit) {
        return rules.listRecent(Math.min(Math.max(limit, 1), 100));
    }

    /** 接收方。 */
    public List<SplitReceiver> listReceivers(String ruleNo) {
        return receivers.listByRule(ruleNo);
    }

    /** 关掉规则。 */
    @Transactional
    public SplitRule closeRule(String ruleNo) {
        SplitRule rule = rules.findByRuleNo(ruleNo)
                .orElseThrow(() -> new BizException("规则不存在：" + ruleNo));
        rule.setStatus("CLOSED");
        rules.updateById(rule);
        return rule;
    }

    /** 分账明细。 */
    public List<SplitRecord> listRecords(String merchantNo, int limit) {
        return records.listRecent(merchantNo, Math.min(Math.max(limit, 1), 200));
    }

    /**
     * 对一笔已成功的支付执行分账。
     *
     * @param intentNo 支付单号
     * @return 本次生成的分账明细，已分过账的直接返回原明细
     */
    @Transactional
    public List<SplitRecord> execute(String intentNo) {
        List<SplitRecord> exists = records.listByIntent(intentNo);
        if (!exists.isEmpty()) {
            return exists;
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT merchant_no, amount_minor, currency, status, settle_amount_minor, fee_minor"
                        + " FROM payment_intent WHERE intent_no = ?", intentNo);
        if (rows.isEmpty()) {
            throw new BizException("支付单不存在：" + intentNo);
        }
        Map<String, Object> pay = rows.get(0);
        if (!"CAPTURED".equals(String.valueOf(pay.get("status")))) {
            throw new BizException("只有已扣款的支付才能分账，当前状态 " + pay.get("status"));
        }
        String merchantNo = String.valueOf(pay.get("merchant_no"));
        String currency = String.valueOf(pay.get("currency"));
        long gross = ((Number) pay.get("amount_minor")).longValue();
        long net = ((Number) pay.get("settle_amount_minor")).longValue();

        SplitRule rule = rules.findActiveByMerchant(merchantNo)
                .orElseThrow(() -> new BizException("商户没有生效的分账规则：" + merchantNo));
        long base = "NET".equals(rule.getBasis()) ? net : gross;
        List<SplitReceiver> list = receivers.listByRule(rule.getRuleNo());
        if (list.isEmpty()) {
            throw new BizException("规则下没有接收方：" + rule.getRuleNo());
        }
        long allocated = 0;
        List<SplitRecord> out = new java.util.ArrayList<>();
        for (SplitReceiver r : list) {
            long amount = Math.round(base * (r.getRatioBp() == null ? 0 : r.getRatioBp()) / 10000.0)
                    + (r.getFixedMinor() == null ? 0L : r.getFixedMinor());
            if (amount <= 0) {
                continue;
            }
            allocated += amount;
            if (allocated > base) {
                throw new BizException("分账金额超过可分基数 " + base + " 分，请检查比例与固定额");
            }
            SplitRecord rec = new SplitRecord();
            rec.setSplitNo(no("SPL"));
            rec.setIntentNo(intentNo);
            rec.setMerchantNo(merchantNo);
            rec.setRuleNo(rule.getRuleNo());
            rec.setReceiverNo(r.getReceiverNo());
            rec.setReceiverName(r.getReceiverName());
            rec.setReceiverType(r.getReceiverType());
            rec.setAmountMinor(amount);
            rec.setCurrency(currency);
            rec.setStatus("CREATED");
            records.insert(rec);
            out.add(rec);
        }
        log.info("split executed intent={} rule={} parts={} base={} allocated={} retain={}",
                intentNo, rule.getRuleNo(), out.size(), base, allocated, base - allocated);
        return out;
    }

    private String no(String prefix) {
        return prefix + LocalDateTime.now().format(TS)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    /**
     * 生成接收方结算单：把待结算的分账明细按「接收方 + 币种」汇总到指定结算日。
     *
     * <p>明细一被汇总就翻成 SETTLED，因此重跑不会重复计钱；同一天同一接收方复用原单累加。
     *
     * @param date 结算日，空则取今天
     * @return 本次涉及的结算单
     */
    @Transactional
    public List<SplitSettlement> settle(LocalDate date) {
        LocalDate settleDate = date == null ? LocalDate.now() : date;
        List<SplitRecord> pending = records.listCreated(5000);
        if (pending.isEmpty()) {
            return List.of();
        }
        Map<String, List<SplitRecord>> groups = new java.util.LinkedHashMap<>();
        for (SplitRecord r : pending) {
            if (r.getCreatedAt() != null && r.getCreatedAt().toLocalDate().isAfter(settleDate)) {
                continue;
            }
            groups.computeIfAbsent(r.getReceiverNo() + "|" + r.getCurrency(), k -> new java.util.ArrayList<>()).add(r);
        }
        List<SplitSettlement> out = new java.util.ArrayList<>();
        for (List<SplitRecord> group : groups.values()) {
            SplitRecord first = group.get(0);
            long amount = group.stream().mapToLong(r -> r.getAmountMinor() == null ? 0L : r.getAmountMinor()).sum();
            SplitSettlement s = settlements.findKey(first.getReceiverNo(), settleDate, first.getCurrency())
                    .orElseGet(() -> {
                        SplitSettlement fresh = new SplitSettlement();
                        fresh.setSettleNo(no("SS"));
                        fresh.setReceiverNo(first.getReceiverNo());
                        fresh.setReceiverName(first.getReceiverName());
                        fresh.setReceiverType(first.getReceiverType());
                        fresh.setSettleDate(settleDate);
                        fresh.setAmountMinor(0L);
                        fresh.setCurrency(first.getCurrency());
                        fresh.setRecordCount(0);
                        fresh.setStatus("PENDING");
                        return fresh;
                    });
            if ("PAID".equals(s.getStatus())) {
                throw new BizException("结算单已打款，不能再汇总：" + s.getSettleNo());
            }
            s.setAmountMinor((s.getAmountMinor() == null ? 0L : s.getAmountMinor()) + amount);
            s.setRecordCount((s.getRecordCount() == null ? 0 : s.getRecordCount()) + group.size());
            if (s.getId() == null) {
                settlements.insert(s);
            } else {
                settlements.updateById(s);
            }
            for (SplitRecord r : group) {
                r.setStatus("SETTLED");
                records.updateById(r);
            }
            out.add(s);
        }
        log.info("split settled date={} settlements={}", settleDate, out.size());
        return out;
    }

    /** 结算单列表。 */
    public List<SplitSettlement> listSettlements(String status, int limit) {
        return settlements.listRecent(status, Math.min(Math.max(limit, 1), 200));
    }

    /**
     * 打款：只允许 PENDING 的单子，重复打款直接拒。
     *
     * @param settleNo 结算单号
     * @return 打款后的结算单
     */
    @Transactional
    public SplitSettlement pay(String settleNo) {
        SplitSettlement s = settlements.findBySettleNo(settleNo)
                .orElseThrow(() -> new BizException("结算单不存在：" + settleNo));
        if ("PAID".equals(s.getStatus())) {
            throw new BizException("该结算单已打款");
        }
        s.setStatus("PAID");
        s.setPaidAt(LocalDateTime.now());
        settlements.updateById(s);
        return s;
    }
}