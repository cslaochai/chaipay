package com.chaipay.settlement.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.payment.entity.PaymentAttempt;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentAttemptRepository;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.settlement.entity.ReconRecord;
import com.chaipay.settlement.repository.ReconRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 对账：内部成功流水 vs 渠道结算对账单，逐笔按 channelRef 匹配。
 * 演示版会确定性地注入三类差错（渠道多、金额不符、渠道少），
 * 真实环境把 buildChannelStatement 换成解析渠道 CSV/SFTP 文件即可。
 */
@Service
public class ReconService {

    private static final Logger log = LoggerFactory.getLogger(ReconService.class);

    private final PaymentAttemptRepository attempts;
    private final PaymentIntentRepository intents;
    private final ReconRecordRepository records;

    public ReconService(PaymentAttemptRepository attempts, PaymentIntentRepository intents,
                        ReconRecordRepository records) {
        this.attempts = attempts;
        this.intents = intents;
        this.records = records;
    }

    /**
     * 跑对账：拉渠道账单与本地流水逐笔比对并落记录。
     */
    @Transactional
    public Summary run(LocalDate date) {
        List<PaymentAttempt> internal = attempts.findByCreatedAtBetweenOrderByIdAsc(
                        date.atStartOfDay(), date.plusDays(1).atStartOfDay()).stream()
                .filter(a -> a.getStatus() == Enums.AttemptStatus.SUCCEEDED)
                .toList();

        if (internal.isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "当日没有成功交易可对账：" + date);
        }

        records.deleteByReconDate(date);

        Map<String, StatementLine> statement = buildChannelStatement(internal);

        int matched = 0;
        int amountMismatch = 0;
        int missingInChannel = 0;
        int missingInternal = 0;

        for (PaymentAttempt attempt : internal) {
            PaymentIntent intent = intents.findByIntentNo(attempt.getIntentNo()).orElse(null);
            String currency = intent == null ? attempt.getCurrency() : intent.getSettleCurrency();
            StatementLine line = statement.remove(attempt.getChannelRef());

            ReconRecord record = new ReconRecord();
            record.setReconId(IdGen.next("RCN"));
            record.setReconDate(date);
            record.setChannelCode(attempt.getChannelCode());
            record.setCurrency(currency);
            record.setChannelRef(attempt.getChannelRef());
            record.setIntentNo(attempt.getIntentNo());
            record.setAttemptNo(attempt.getAttemptNo());
            record.setInternalAmountMinor(attempt.getSettleAmountMinor());
            record.setInternalFeeMinor(attempt.getChannelCostMinor());

            if (line == null) {
                record.setStatus(Enums.ReconStatus.MISSING_IN_CHANNEL);
                record.setChannelAmountMinor(0);
                record.setChannelFeeMinor(0);
                record.setDiffMinor(attempt.getSettleAmountMinor());
                record.setRemark("内部有成功流水，渠道对账单缺失（短款）");
                missingInChannel++;
            } else {
                record.setChannelAmountMinor(line.amountMinor());
                record.setChannelFeeMinor(line.feeMinor());
                long diff = attempt.getSettleAmountMinor() - line.amountMinor();
                record.setDiffMinor(diff);
                if (diff == 0 && attempt.getChannelCostMinor() == line.feeMinor()) {
                    record.setStatus(Enums.ReconStatus.MATCHED);
                    record.setRemark("金额与手续费一致");
                    matched++;
                } else {
                    record.setStatus(Enums.ReconStatus.AMOUNT_MISMATCH);
                    record.setRemark("金额/手续费不一致，待人工核实");
                    amountMismatch++;
                }
            }
            records.save(record);
        }

        for (StatementLine line : statement.values()) {
            ReconRecord record = new ReconRecord();
            record.setReconId(IdGen.next("RCN"));
            record.setReconDate(date);
            record.setChannelCode(line.channelCode());
            record.setCurrency(line.currency());
            record.setChannelRef(line.channelRef());
            record.setInternalAmountMinor(0);
            record.setChannelAmountMinor(line.amountMinor());
            record.setInternalFeeMinor(0);
            record.setChannelFeeMinor(line.feeMinor());
            record.setDiffMinor(-line.amountMinor());
            record.setStatus(Enums.ReconStatus.MISSING_INTERNAL);
            record.setRemark("渠道有扣款，内部无记录（长款），需补单或挂账");
            records.save(record);
            missingInternal++;
        }

        log.info("reconcile date={} internal={} matched={} amountMismatch={} missingInChannel={} missingInternal={}",
                 date, internal.size(), matched, amountMismatch, missingInChannel, missingInternal);
        return new Summary(date, internal.size(), matched, amountMismatch, missingInChannel, missingInternal);
    }

    /**
     * 模拟渠道对账单。真实实现：从渠道 SFTP 拉 CSV，解析出 channelRef/金额/手续费。
     */
    private Map<String, StatementLine> buildChannelStatement(List<PaymentAttempt> internal) {
        Map<String, StatementLine> statement = new HashMap<>();
        for (int i = 0; i < internal.size(); i++) {
            PaymentAttempt attempt = internal.get(i);
            PaymentIntent intent = intents.findByIntentNo(attempt.getIntentNo()).orElse(null);
            String currency = intent == null ? attempt.getCurrency() : intent.getSettleCurrency();

            // 每 18 笔抽掉一笔：渠道少（短款）
            if ((i + 1) % 18 == 0) {
                continue;
            }
            long amount = attempt.getSettleAmountMinor();
            // 每 22 笔改一笔金额：金额不符
            if ((i + 1) % 22 == 0) {
                amount += 500;
            }
            statement.put(attempt.getChannelRef(), new StatementLine(
                    attempt.getChannelCode(), currency, attempt.getChannelRef(),
                    amount, attempt.getChannelCostMinor()));
        }
        // 每 30 笔伪造一笔渠道多扣：长款
        for (int i = 0; i + 1 < internal.size(); i++) {
            if ((i + 1) % 30 == 0) {
                PaymentAttempt pivot = internal.get(i);
                PaymentIntent intent = intents.findByIntentNo(pivot.getIntentNo()).orElse(null);
                String currency = intent == null ? pivot.getCurrency() : intent.getSettleCurrency();
                String ghostRef = "ch_ghost_" + i;
                statement.put(ghostRef, new StatementLine(pivot.getChannelCode(), currency,
                        ghostRef, 1200, 0));
            }
        }
        return statement;
    }

    @Transactional
    public ReconRecord resolve(String reconId, String remark) {
        ReconRecord record = records.findByReconId(reconId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "对账记录不存在：" + reconId));
        record.setStatus(Enums.ReconStatus.RESOLVED);
        record.setRemark(remark == null ? "人工核实后处理" : remark);
        record.setResolvedAt(LocalDateTime.now());
        return records.save(record);
    }

    /**
     * 对账记录分页。
     *
     * @param date     对账日，可空
     * @param status   结果，可空
     * @param keyword  关键字，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<ReconRecord> page(LocalDate date, String status, String keyword,
                                                                int pageNum, int pageSize) {
        Enums.ReconStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = Enums.ReconStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return new com.chaipay.common.base.PageResult<>(List.of(), 0, pageNum, pageSize, 0);
            }
        }
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<ReconRecord> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(records.page(date, parsed, keyword, page));
    }

    /**
     * 某天的对账记录。
     */
    public List<ReconRecord> list(LocalDate date) {
        return date == null ? records.findAllByOrderByIdDesc() : records.findByReconDateOrderByIdAsc(date);
    }

    /**
     * 未处理的差错单。
     */
    public List<ReconRecord> exceptions() {
        return records.findAllByOrderByIdDesc().stream()
                .filter(r -> r.getStatus() != Enums.ReconStatus.MATCHED && r.getStatus() != Enums.ReconStatus.RESOLVED)
                .toList();
    }

    /**
     * 差错单分页：不把整表捞进内存过滤。
     *
     * @param keyword  交易单号/对账号，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<ReconRecord> pageExceptions(String keyword, int pageNum, int pageSize) {
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<ReconRecord> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(records.pageExceptions(keyword, page));
    }

    /**
     * 未处理差错数量，用于看板告警。
     */
    public long openExceptionCount() {
        return records.countByStatusNotIn(List.of(Enums.ReconStatus.MATCHED, Enums.ReconStatus.RESOLVED));
    }

    public record StatementLine(String channelCode, String currency, String channelRef,
                                long amountMinor, long feeMinor) {
    }

    public record Summary(LocalDate date, int internalCount, int matched, int amountMismatch,
                          int missingInChannel, int missingInternal) {
    }
}
