package com.chaipay.reserve.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.repository.MerchantRepository;
import com.chaipay.outbox.OutboxService;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.entity.SettlementHold;
import com.chaipay.settlement.entity.SettlementItem;
import com.chaipay.settlement.entity.SettlementRelease;
import com.chaipay.settlement.mapper.SettlementHoldMapper;
import com.chaipay.settlement.mapper.SettlementReleaseMapper;
import com.chaipay.settlement.repository.SettlementBatchRepository;
import com.chaipay.settlement.repository.SettlementItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 结算保证金：按商户留存比例把待结算按住一部分，观察期满再放回。
 * 钱一直在平台备付金里，动的是负债科目——待结算减少、保证金增加，商户可打款余额随之变小。
 */
@Service
public class ReserveService {

    private static final Logger log = LoggerFactory.getLogger(ReserveService.class);

    private final SettlementHoldMapper holds;
    private final SettlementReleaseMapper releases;
    private final SettlementBatchRepository batches;
    private final SettlementItemRepository batchItems;
    private final PaymentIntentRepository intents;
    private final MerchantRepository merchants;
    private final LedgerService ledgerService;
    private final OutboxService outbox;

    public ReserveService(SettlementHoldMapper holds, SettlementReleaseMapper releases,
                          SettlementBatchRepository batches, SettlementItemRepository batchItems,
                          PaymentIntentRepository intents, MerchantRepository merchants,
                          LedgerService ledgerService, OutboxService outbox) {
        this.holds = holds;
        this.releases = releases;
        this.batches = batches;
        this.batchItems = batchItems;
        this.intents = intents;
        this.merchants = merchants;
        this.ledgerService = ledgerService;
        this.outbox = outbox;
    }

    /**
     * 暂扣列表：可按商户与状态过滤，商户名一并带出，页面不用再查一次。
     *
     * @param merchantNo 商户号，可空
     * @param status     HOLDING / RELEASED，可空
     * @return 暂扣行
     */
    /**
     * 暂扣分页：条件与总数下推，商户名按当前页批量补。
     *
     * @param merchantNo 商户号，可空
     * @param status     状态，可空
     * @param pageNum    页码
     * @param pageSize   每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<HoldRow> holdsPage(String merchantNo, String status,
                                                                 int pageNum, int pageSize) {
        boolean byMerchant = merchantNo != null && !merchantNo.isBlank();
        Enums.HoldStatus target = parseStatus(status);
        var query = Wrappers.<SettlementHold>lambdaQuery();
        if (byMerchant) {
            query.eq(SettlementHold::getMerchantNo, merchantNo.trim());
        }
        if (target != null) {
            query.eq(SettlementHold::getStatus, target);
        }
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<SettlementHold> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        var result = holds.selectPage(page, query.orderByDesc(SettlementHold::getId));
        Map<String, String> names = merchantNames(result.getRecords());
        return com.chaipay.common.base.PageResult.of(result,
                h -> row(h, names.get(h.getMerchantNo())));
    }

    /**
     * 释放流水分页。
     *
     * @param holdNo   暂扣号，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<SettlementRelease> releasesPage(String holdNo,
                                                                              int pageNum, int pageSize) {
        var query = Wrappers.<SettlementRelease>lambdaQuery();
        if (holdNo != null && !holdNo.isBlank()) {
            query.eq(SettlementRelease::getHoldNo, holdNo.trim());
        }
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<SettlementRelease> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(
                releases.selectPage(page, query.orderByDesc(SettlementRelease::getId)));
    }

    public List<HoldRow> holds(String merchantNo, String status) {
        boolean byMerchant = merchantNo != null && !merchantNo.isBlank();
        Enums.HoldStatus target = parseStatus(status);
        var query = Wrappers.<SettlementHold>lambdaQuery();
        if (byMerchant) {
            query.eq(SettlementHold::getMerchantNo, merchantNo.trim());
        }
        if (target != null) {
            query.eq(SettlementHold::getStatus, target);
        }
        query.orderByDesc(SettlementHold::getId);
        List<SettlementHold> source = holds.selectList(query);
        Map<String, String> names = merchantNames(source);
        return source.stream().map(h -> row(h, names.get(h.getMerchantNo()))).toList();
    }

    /**
     * 按币种汇总：在扣、已释放各多少，页面顶部指标卡用。
     */
    public List<SummaryRow> summary() {
        Map<String, long[]> agg = new TreeMap<>();
        for (SettlementHold hold : holds.selectList(
                Wrappers.<SettlementHold>lambdaQuery().orderByDesc(SettlementHold::getId))) {
            long[] v = agg.computeIfAbsent(hold.getCurrency(), k -> new long[4]);
            if (hold.getStatus() == Enums.HoldStatus.HOLDING) {
                v[0] += hold.getAmountMinor();
                v[2]++;
            } else {
                v[1] += hold.getAmountMinor();
                v[3]++;
            }
        }
        return agg.entrySet().stream()
                .map(e -> new SummaryRow(e.getKey(), e.getValue()[0], e.getValue()[1],
                        e.getValue()[2], e.getValue()[3]))
                .toList();
    }

    /**
     * 释放流水：可按暂扣号过滤。
     *
     * @param holdNo 暂扣号，可空
     * @return 释放记录
     */
    public List<SettlementRelease> releases(String holdNo) {
        if (holdNo == null || holdNo.isBlank()) {
            return releases.selectList(
                    Wrappers.<SettlementRelease>lambdaQuery().orderByDesc(SettlementRelease::getId));
        }
        return releases.selectList(Wrappers.<SettlementRelease>lambdaQuery()
                .eq(SettlementRelease::getHoldNo, holdNo.trim())
                .orderByDesc(SettlementRelease::getId));
    }

    /**
     * 手工暂扣：风控冻结、拒付冻结、人工留存都走这里。
     *
     * @param merchantNo  商户号
     * @param currency    结算币种
     * @param amountMinor 金额（分）
     * @param holdType    类型：RISK / DISPUTE / RESERVE / MANUAL
     * @param reason      原因
     * @return 暂扣行
     */
    @Transactional
    public HoldRow accrue(String merchantNo, String currency, long amountMinor, String holdType, String reason) {
        SettlementHold hold = doAccrue(merchantNo, currency, amountMinor, parseType(holdType), reason);
        return row(hold, merchantName(merchantNo));
    }

    /**
     * 跑完清算批后按商户留存比例计提：净额 × 留存比例，逐商户出一条暂扣。
     * 同一批次只计提一次，重跑直接拦掉，避免重复扣。
     *
     * @param batchNo 结算批次号
     * @return 本次新增的暂扣行
     */
    @Transactional
    public List<HoldRow> accrueForBatch(String batchNo) {
        SettlementBatch batch = batches.findByBatchNo(batchNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "结算批次不存在：" + batchNo));
        if (holds.selectCount(Wrappers.<SettlementHold>lambdaQuery()
                .like(SettlementHold::getReason, batchNo)) > 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, "该批次已计提过保证金：" + batchNo);
        }

        Map<String, Long> netByMerchant = new LinkedHashMap<>();
        for (SettlementItem item : batchItems.findByBatchNoOrderByIdAsc(batchNo)) {
            PaymentIntent intent = intents.findByIntentNo(item.getIntentNo()).orElse(null);
            if (intent == null) {
                continue;
            }
            netByMerchant.merge(intent.getMerchantNo(), item.getNetMinor(), Long::sum);
        }

        List<HoldRow> created = new ArrayList<>();
        for (Map.Entry<String, Long> entry : netByMerchant.entrySet()) {
            Merchant merchant = merchants.findByMerchantNo(entry.getKey()).orElse(null);
            if (merchant == null || merchant.getReserveRateBps() <= 0) {
                continue;
            }
            long amount = entry.getValue() * merchant.getReserveRateBps() / 10_000L;
            if (amount <= 0) {
                continue;
            }
            String reason = "批次 " + batchNo + " 按 " + percent(merchant.getReserveRateBps()) + " 留存";
            SettlementHold hold = doAccrue(merchant.getMerchantNo(), batch.getCurrency(), amount,
                    Enums.HoldType.RESERVE, reason);
            created.add(row(hold, merchant.getName()));
        }
        if (created.isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "该批次没有需要留存的商户（留存比例为 0 或净额为 0）");
        }
        return created;
    }

    /**
     * 查一笔暂扣，不存在直接抛，供审批执行器回查用。
     *
     * @param holdNo 暂扣号
     * @return 暂扣行
     */
    public HoldRow find(String holdNo) {
        SettlementHold hold = holds.selectOne(Wrappers.<SettlementHold>lambdaQuery()
                .eq(SettlementHold::getHoldNo, holdNo));
        if (hold == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "暂扣不存在：" + holdNo);
        }
        return row(hold, merchantName(hold.getMerchantNo()));
    }

    /**
     * 释放一笔暂扣，全额退回商户待结算。
     *
     * @param holdNo 暂扣号
     * @return 释放后的暂扣行
     */
    @Transactional
    public HoldRow release(String holdNo) {
        return release(holdNo, null);
    }

    /**
     * 释放一笔暂扣并保留释放原因（审批原因或到期说明），原因追加到暂扣记录的 reason 上，
     * 不新增表字段；重复释放由 releaseOne 的状态判断拒绝，保持幂等。
     */
    @Transactional
    public HoldRow release(String holdNo, String reason) {
        SettlementHold hold = releaseOne(holdNo, reason);
        return row(hold, merchantName(hold.getMerchantNo()));
    }

    /**
     * 到期释放：只放 RESERVE 类型，按商户配置的观察天数判断，风控与拒付冻结需人工处理。
     *
     * @return 本次释放的暂扣行
     */
    @Transactional
    public List<HoldRow> releaseDue() {
        List<HoldRow> released = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (SettlementHold hold : holds.selectList(Wrappers.<SettlementHold>lambdaQuery()
                .eq(SettlementHold::getStatus, Enums.HoldStatus.HOLDING)
                .orderByDesc(SettlementHold::getId))) {
            if (hold.getHoldType() != Enums.HoldType.RESERVE) {
                continue;
            }
            Merchant merchant = merchants.findByMerchantNo(hold.getMerchantNo()).orElse(null);
            int days = merchant == null ? 90 : merchant.getReserveHoldDays();
            if (hold.getCreatedAt().plusDays(days).isAfter(now)) {
                continue;
            }
            released.add(row(releaseOne(hold.getHoldNo(), "观察期到期自动释放"),
                    merchant == null ? hold.getMerchantNo() : merchant.getName()));
        }
        if (released.isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "没有到期的保证金，检查商户观察天数与留存时间");
        }
        return released;
    }

    /* ---------------- 内部 ---------------- */

    private SettlementHold doAccrue(String merchantNo, String currency, long amountMinor,
                                    Enums.HoldType type, String reason) {
        if (amountMinor <= 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, "暂扣金额必须大于 0");
        }
        String payableAccount = payableAccount(merchantNo, currency);
        long payable = -ledgerService.balanceOf(payableAccount);
        if (payable < amountMinor) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "商户可结算余额不足：可结 " + money(payable) + "，本次需留存 "
                            + money(amountMinor) + " " + currency);
        }

        SettlementHold hold = new SettlementHold();
        hold.setHoldNo(IdGen.next("HLD"));
        hold.setMerchantNo(merchantNo);
        hold.setHoldType(type);
        hold.setAmountMinor(amountMinor);
        hold.setCurrency(currency);
        hold.setReason(reason == null || reason.isBlank() ? "运营手工留存" : reason);
        hold.setStatus(Enums.HoldStatus.HOLDING);

        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit(payableAccount, "商户待结算:" + merchantNo,
                Enums.AccountType.LIABILITY, amountMinor, currency));
        postings.add(PostingDTO.credit(reserveAccount(merchantNo, currency), "商户保证金:" + merchantNo,
                Enums.AccountType.LIABILITY, amountMinor, currency));
        ledgerService.post(Enums.LedgerBizType.RESERVE_HOLD, hold.getHoldNo(), postings);

        holds.insert(hold);
        outbox.publish("settlement.reserve.held", hold.getHoldNo(),
                String.format("{\"holdNo\":\"%s\",\"merchantNo\":\"%s\",\"amount\":%d,\"currency\":\"%s\",\"type\":\"%s\"}",
                        hold.getHoldNo(), merchantNo, amountMinor, currency, type.name()));
        log.info("reserve held no={} merchant={} amount={} {} type={}",
                hold.getHoldNo(), merchantNo, amountMinor, currency, type);
        return hold;
    }

    private SettlementHold releaseOne(String holdNo, String reason) {
        SettlementHold hold = holds.selectOne(Wrappers.<SettlementHold>lambdaQuery()
                .eq(SettlementHold::getHoldNo, holdNo));
        if (hold == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "暂扣不存在：" + holdNo);
        }
        if (hold.getStatus() != Enums.HoldStatus.HOLDING) {
            throw new BizException(HttpStatus.BAD_REQUEST, "该暂扣已释放：" + holdNo);
        }
        long amount = hold.getAmountMinor();
        String releaseNo = IdGen.next("HRL");

        // DISPUTE 型暂扣由拒付开案登记，本金与处理费当时已直接借记 L-PAYABLE，
        // 资金从未进入 L-RESERVE 科目；释放时只置状态与流水，不得再做 RESERVE_RELEASE 分录，
        // 否则会凭空虚增商户待结算。其余类型（RESERVE/RISK/MANUAL）走 doAccrue 的账本转移，需冲回。
        if (hold.getHoldType() != Enums.HoldType.DISPUTE) {
            List<PostingDTO> postings = new ArrayList<>();
            postings.add(PostingDTO.debit(reserveAccount(hold.getMerchantNo(), hold.getCurrency()),
                    "商户保证金:" + hold.getMerchantNo(), Enums.AccountType.LIABILITY, amount, hold.getCurrency()));
            postings.add(PostingDTO.credit(payableAccount(hold.getMerchantNo(), hold.getCurrency()),
                    "商户待结算:" + hold.getMerchantNo(), Enums.AccountType.LIABILITY, amount, hold.getCurrency()));
            ledgerService.post(Enums.LedgerBizType.RESERVE_RELEASE, releaseNo, postings);
        }

        SettlementRelease release = new SettlementRelease();
        release.setReleaseNo(releaseNo);
        release.setHoldNo(hold.getHoldNo());
        release.setAmountMinor(amount);
        release.setReleasedAt(LocalDateTime.now());
        releases.insert(release);

        hold.setStatus(Enums.HoldStatus.RELEASED);
        String cause = reason == null || reason.isBlank() ? "释放审批通过" : reason.trim();
        String base = hold.getReason() == null ? "" : hold.getReason();
        hold.setReason((base + "｜释放 " + releaseNo + "：" + cause));
        holds.updateById(hold);
        outbox.publish("settlement.reserve.released", releaseNo,
                String.format("{\"releaseNo\":\"%s\",\"holdNo\":\"%s\",\"amount\":%d,\"currency\":\"%s\"}",
                        releaseNo, hold.getHoldNo(), amount, hold.getCurrency()));
        log.info("reserve released no={} hold={} merchant={} amount={} {}",
                releaseNo, hold.getHoldNo(), hold.getMerchantNo(), amount, hold.getCurrency());
        return hold;
    }

    private String payableAccount(String merchantNo, String currency) {
        return "L-PAYABLE:" + merchantNo + ":" + currency;
    }

    private String reserveAccount(String merchantNo, String currency) {
        return "L-RESERVE:" + merchantNo + ":" + currency;
    }

    private Map<String, String> merchantNames(List<SettlementHold> source) {
        Map<String, String> names = new LinkedHashMap<>();
        for (SettlementHold hold : source) {
            names.computeIfAbsent(hold.getMerchantNo(), this::merchantName);
        }
        return names;
    }

    private String merchantName(String merchantNo) {
        return merchants.findByMerchantNo(merchantNo).map(Merchant::getName).orElse(merchantNo);
    }

    private HoldRow row(SettlementHold hold, String merchantName) {
        return new HoldRow(hold.getHoldNo(), hold.getMerchantNo(),
                merchantName == null ? hold.getMerchantNo() : merchantName,
                hold.getHoldType().name(), hold.getAmountMinor(), hold.getCurrency(),
                hold.getReason(), hold.getStatus().name(), hold.getCreatedAt());
    }

    private Enums.HoldStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return Enums.HoldStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "非法暂扣状态：" + status);
        }
    }

    private Enums.HoldType parseType(String type) {
        if (type == null || type.isBlank()) {
            return Enums.HoldType.MANUAL;
        }
        try {
            return Enums.HoldType.valueOf(type.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "非法暂扣类型：" + type);
        }
    }

    private String percent(int bps) {
        return String.format("%.2f%%", bps / 100.0);
    }

    private String money(long minor) {
        return String.format("%.2f", minor / 100.0);
    }

    /** 暂扣行：页面直接展示，商户名已带出。 */
    public record HoldRow(String holdNo, String merchantNo, String merchantName, String holdType,
                          long amountMinor, String currency, String reason, String status,
                          LocalDateTime createdAt) {
    }

    /** 汇总行：按币种。 */
    public record SummaryRow(String currency, long holdingMinor, long releasedMinor,
                             long holdingCount, long releasedCount) {
    }
}
