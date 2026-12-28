package com.chaipay.settlement.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.settlement.entity.BankReturn;
import com.chaipay.settlement.entity.PayoutApproval;
import com.chaipay.settlement.entity.PayoutItem;
import com.chaipay.settlement.entity.PayoutSchedule;
import com.chaipay.settlement.entity.SettlementHold;
import com.chaipay.settlement.entity.SettlementPayout;
import com.chaipay.settlement.mapper.SettlementHoldMapper;
import com.chaipay.settlement.repository.BankReturnRepository;
import com.chaipay.settlement.repository.PayoutApprovalRepository;
import com.chaipay.settlement.repository.PayoutItemRepository;
import com.chaipay.settlement.repository.PayoutScheduleRepository;
import com.chaipay.settlement.repository.SettlementItemRepository;
import com.chaipay.settlement.repository.SettlementPayoutRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 出款单：把「商户待结算」负债变成一张可审批、可提交、可回执、可退票的单子。
 * 净额永远等于账本可打款余额，明细负责解释这个净额是怎么来的。
 */
@Service
public class PayoutService {

    private static final Logger log = LoggerFactory.getLogger(PayoutService.class);

    private final SettlementPayoutRepository payouts;
    private final PayoutItemRepository payoutItems;
    private final PayoutApprovalRepository approvalRepo;
    private final PayoutScheduleRepository schedules;
    private final SettlementItemRepository batchItems;
    private final LedgerService ledgerService;
    private final OutboxService outbox;
    private final SettlementHoldMapper holds;
    private final com.chaipay.channel.chaibank.ChaiBankService chaiBank;
    private final ReconPayoutGuard reconGuard;
    private final BankReturnRepository returns;

    public PayoutService(SettlementPayoutRepository payouts, PayoutItemRepository payoutItems,
                         PayoutApprovalRepository approvalRepo,
                         PayoutScheduleRepository schedules,
                         SettlementItemRepository batchItems,
                         LedgerService ledgerService, OutboxService outbox,
                         SettlementHoldMapper holds,
                         com.chaipay.channel.chaibank.ChaiBankService chaiBank,
                         ReconPayoutGuard reconGuard, BankReturnRepository returns) {
        this.payouts = payouts;
        this.payoutItems = payoutItems;
        this.approvalRepo = approvalRepo;
        this.schedules = schedules;
        this.batchItems = batchItems;
        this.ledgerService = ledgerService;
        this.outbox = outbox;
        this.holds = holds;
        this.chaiBank = chaiBank;
        this.reconGuard = reconGuard;
        this.returns = returns;
    }

    /**
     * 打款单列表。
     */
    public List<SettlementPayout> list() {
        return payouts.findAllByOrderByIdDesc();
    }

    /**
     * 打款单下的明细。
     */
    public List<PayoutItem> items(String payoutNo) {
        return payoutItems.findByPayoutNoOrderByIdAsc(payoutNo);
    }

    /** 生成出款单：只算钱、不动账；提交银行时才真正扣减备付金 */
    @Transactional
    public SettlementPayout create(String merchantNo, String currency) {
        String accountNo = "L-PAYABLE:" + merchantNo + ":" + currency;
        long payable = -ledgerService.balanceOf(accountNo);
        if (payable <= 0) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "商户可结算余额不足：" + payable + " " + currency + "，无需出款");
        }

        PayoutSchedule policy = currentPolicy();
        if (policy != null && payable < policy.getMinAmountMinor()) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "低于起打金额，顺延至下个结算周期：可结 " + payable
                            + "，起打 " + policy.getMinAmountMinor() + "（" + policy.getCycleType() + "）");
        }

        boolean pending = payouts.existsPending(merchantNo, currency);
        if (pending) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "该商户已有未完成的出款单（含被复核退回的），请先处理完再发起");
        }

        LocalDate lastEnd = payouts.maxPeriodEnd(merchantNo, currency);
        LocalDate afterDate = lastEnd == null || lastEnd.equals(LocalDate.MIN) ? null : lastEnd;

        List<PayoutItem> lines = new ArrayList<>();
        long gross = 0;
        long fee = 0;
        int count = 0;
        LocalDate start = null;
        LocalDate end = null;

        for (Map<String, Object> trade : batchItems.payoutTrades(merchantNo, currency, afterDate)) {
            String intentNo = String.valueOf(trade.get("intent_no"));
            long grossMinor = asLong(trade.get("gross_minor"));
            long costMinor = asLong(trade.get("channel_cost_minor"));
            LocalDate bizDate = toDate(trade.get("settle_date"));
            gross += grossMinor;
            fee += costMinor;
            count++;
            if (start == null || bizDate.isBefore(start)) {
                start = bizDate;
            }
            if (end == null || bizDate.isAfter(end)) {
                end = bizDate;
            }
            lines.add(line(PayoutItem.TRADE, intentNo, bizDate, grossMinor, currency));
        }

        long netFromItems = gross - fee;
        long adjust = payable - netFromItems;

        // 在扣暂扣已由 ReserveService / 拒付开案通过账本从 L-PAYABLE 转出，payable 里已扣过一次。
        // 这里只把笼统的「账本差额」按暂扣号拆成可解释明细，绝不再扣一次钱，否则双重扣减。
        List<SettlementHold> holding = holds.selectList(Wrappers.<SettlementHold>lambdaQuery()
                .eq(SettlementHold::getMerchantNo, merchantNo)
                .eq(SettlementHold::getCurrency, currency)
                .eq(SettlementHold::getStatus, Enums.HoldStatus.HOLDING)
                .orderByAsc(SettlementHold::getId));
        long holdTotal = 0;
        for (SettlementHold hold : holding) {
            if (hold.getAmountMinor() != null && hold.getAmountMinor() > 0) {
                holdTotal += hold.getAmountMinor();
            }
        }
        // HOLD 明细记 -holdTotal，ADJUST 只需补剩下的差额，明细合计仍等于净额
        long residualAdjust = adjust + holdTotal;

        SettlementPayout payout = new SettlementPayout();
        payout.setPayoutNo(IdGen.next("PYO"));
        payout.setMerchantNo(merchantNo);
        payout.setSettleAccountNo("SETTLE-" + merchantNo);
        payout.setCurrency(currency);
        payout.setPeriodStart(start == null ? LocalDate.now() : start);
        payout.setPeriodEnd(end == null ? LocalDate.now() : end);
        payout.setItemCount(count);
        payout.setGrossMinor(gross);
        payout.setRefundMinor(0);
        payout.setChargebackMinor(0);
        payout.setFeeMinor(fee);
        payout.setFxCostMinor(0);
        payout.setAdjustMinor(residualAdjust);
        payout.setNetMinor(payable);
        payout.setStatus(Enums.PayoutStatus.CALCULATED);
        payouts.save(payout);

        for (PayoutItem line : lines) {
            line.setPayoutNo(payout.getPayoutNo());
            payoutItems.save(line);
        }
        if (fee > 0) {
            PayoutItem feeLine = line(PayoutItem.FEE, "CHANNEL-FEE", payout.getPeriodEnd(), -fee, currency);
            feeLine.setPayoutNo(payout.getPayoutNo());
            payoutItems.save(feeLine);
        }
        // 逐笔列出在扣暂扣：sourceNo 就是暂扣号，商户可直接追溯到拒付案或保证金批次
        for (SettlementHold hold : holding) {
            long amount = hold.getAmountMinor() == null ? 0 : hold.getAmountMinor();
            if (amount <= 0) {
                continue;
            }
            PayoutItem holdLine = line(PayoutItem.HOLD, hold.getHoldNo(),
                    payout.getPeriodEnd(), -amount, currency);
            holdLine.setPayoutNo(payout.getPayoutNo());
            payoutItems.save(holdLine);
        }
        if (residualAdjust != 0) {
            PayoutItem adjustLine = line(PayoutItem.ADJUST, "LEDGER-DIFF",
                    payout.getPeriodEnd(), residualAdjust, currency);
            adjustLine.setPayoutNo(payout.getPayoutNo());
            payoutItems.save(adjustLine);
        }

        log.info("payout created no={} merchant={} net={} items={} adjust={} hold={}",
                 payout.getPayoutNo(), merchantNo, payable, count, residualAdjust, holdTotal);
        return payout;
    }

    /** 提交复核：只把单子推到复核队列，不记账、不回执，钱还在商户待结算上 */
    @Transactional
    public SettlementPayout submit(String payoutNo, String operator) {
        SettlementPayout payout = load(payoutNo);
        if (payout.getStatus() != Enums.PayoutStatus.CALCULATED
                && payout.getStatus() != Enums.PayoutStatus.REJECTED) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "只有待提交或被退回的出款单可以提交复核，当前：" + payout.getStatus());
        }
        payout.setStatus(Enums.PayoutStatus.PENDING_APPROVAL);
        // 重新提交时把上一轮的退回原因清掉；空串而非 null，避免 ORM 默认跳过空字段导致脏值留存
        payout.setFailReason("");
        payouts.save(payout);
        record(payout.getPayoutNo(), 1, operator, "APPLY", "提交复核");
        log.info("payout submitted for approval no={} operator={} net={}",
                 payout.getPayoutNo(), operator, payout.getNetMinor());
        return payout;
    }

    /** 复核通过：记账、出银行回执、推事件，一步到 SUBMITTED，复核人不能是自己 */
    @Transactional
    public SettlementPayout approve(String payoutNo, String operator, String remark) {
        SettlementPayout payout = load(payoutNo);
        if (payout.getStatus() != Enums.PayoutStatus.PENDING_APPROVAL) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "只有待复核的出款单可以通过，当前：" + payout.getStatus());
        }
        PayoutApproval apply = approvalRepo.findLastApply(payoutNo);
        if (apply != null && apply.getApprover() != null && apply.getApprover().equals(operator)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "提交人不能复核自己提交的出款单");
        }
        // 对账门禁：银行对账还有未决差异就不把钱打出去，且必须在记账/提交银行之前，任何入口无法绕过
        reconGuard.assertPayoutAllowed(payout.getMerchantNo(), payout.getCurrency());
        long amount = payout.getNetMinor();
        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit("L-PAYABLE:" + payout.getMerchantNo() + ":" + payout.getCurrency(),
                "商户待结算:" + payout.getMerchantNo(), Enums.AccountType.LIABILITY, amount, payout.getCurrency()));
        postings.add(PostingDTO.credit("A-CASH:PLATFORM:" + payout.getCurrency(), "平台备付金",
                Enums.AccountType.ASSET, amount, payout.getCurrency()));
        ledgerService.post(Enums.LedgerBizType.MERCHANT_PAYOUT, payout.getPayoutNo(), postings);

        payout.setStatus(Enums.PayoutStatus.SUBMITTED);
        payout.setSubmittedAt(LocalDateTime.now());
        // 真正把钱交给银行：指令号直接复用平台出款单号，两边一一对应；
        // 银行没起时退回占位回执，单子仍停在 SUBMITTED，由同步任务或人工收尾
        var submit = chaiBank.submitPayout(payout.getPayoutNo(), payout.getMerchantNo(), payout.getCurrency(),
                amount, payout.getSettleAccountNo());
        payout.setBankReceiptNo(submit.receiptNo() != null ? submit.receiptNo() : IdGen.next("BRC"));
        if (!submit.submitted()) {
            log.warn("payout approved but bank submit skipped no={} reason={}", payoutNo, submit.message());
        }
        payouts.save(payout);
        record(payoutNo, 2, operator, "PASS", blankTo(remark, "复核通过，已提交银行"));
        outbox.publish("merchant.payout.submitted", payout.getPayoutNo(),
                String.format("{\"payoutNo\":\"%s\",\"merchantNo\":\"%s\",\"net\":%d,\"currency\":\"%s\"}",
                        payout.getPayoutNo(), payout.getMerchantNo(), amount, payout.getCurrency()));
        log.info("payout approved no={} operator={} net={}", payoutNo, operator, amount);
        return payout;
    }

    /** 复核退回：单子回到 REJECTED，钱一分未动，财务改完可以重新提交 */
    @Transactional
    public SettlementPayout reject(String payoutNo, String operator, String remark) {
        SettlementPayout payout = load(payoutNo);
        if (payout.getStatus() != Enums.PayoutStatus.PENDING_APPROVAL) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "只有待复核的出款单可以退回，当前：" + payout.getStatus());
        }
        PayoutApproval apply = approvalRepo.findLastApply(payoutNo);
        if (apply != null && apply.getApprover() != null && apply.getApprover().equals(operator)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "提交人不能退回自己提交的出款单");
        }
        String reason = blankTo(remark, "复核退回，未说明原因");
        payout.setStatus(Enums.PayoutStatus.REJECTED);
        payout.setFailReason("复核退回：" + reason);
        payouts.save(payout);
        record(payoutNo, 2, operator, "REJECT", reason);
        log.info("payout rejected no={} operator={} reason={}", payoutNo, operator, reason);
        return payout;
    }

    /** 审批轨迹：提交、通过、退回都在这，前端直接铺时间轴 */
    public List<PayoutApproval> approvals(String payoutNo) {
        return approvalRepo.findByPayoutNoOrderByIdAsc(payoutNo);
    }

    private void record(String payoutNo, int levelNo, String operator, String result, String remark) {
        PayoutApproval approval = new PayoutApproval();
        approval.setApprovalNo(IdGen.next("PAP"));
        approval.setPayoutNo(payoutNo);
        approval.setLevelNo(levelNo);
        approval.setApprover(blankTo(operator, "system"));
        approval.setResult(result);
        approval.setRemark(remark);
        approval.setApprovedAt(LocalDateTime.now());
        approvalRepo.save(approval);
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    /** 银行到账回执 */
    @Transactional
    public SettlementPayout complete(String payoutNo) {
        return complete(payoutNo, null);
    }

    /**
     * 银行到账回执：银行给了正式回执号就用银行的，平台自编的只作提交占位。
     *
     * @param payoutNo      打款单号
     * @param bankReceiptNo 银行回执号，可空
     * @return 打款单
     */
    @Transactional
    public SettlementPayout complete(String payoutNo, String bankReceiptNo) {
        SettlementPayout payout = load(payoutNo);
        if (payout.getStatus() != Enums.PayoutStatus.SUBMITTED) {
            throw new BizException(HttpStatus.BAD_REQUEST, "只有已提交的出款单可以确认到账");
        }
        if (bankReceiptNo != null && !bankReceiptNo.isBlank()) {
            payout.setBankReceiptNo(bankReceiptNo);
        }
        payout.setStatus(Enums.PayoutStatus.SUCCESS);
        payout.setCompletedAt(LocalDateTime.now());
        payouts.save(payout);
        outbox.publish("merchant.payout.success", payout.getPayoutNo(),
                String.format("{\"payoutNo\":\"%s\",\"receipt\":\"%s\"}",
                        payout.getPayoutNo(), payout.getBankReceiptNo()));
        return payout;
    }

    /** 出款失败或银行退票：钱回到商户待结算，负债重新挂起 */
    @Transactional
    public SettlementPayout reverse(String payoutNo, Enums.PayoutStatus targetStatus, String reason) {
        SettlementPayout payout = load(payoutNo);
        if (payout.getStatus() != Enums.PayoutStatus.SUBMITTED
                && payout.getStatus() != Enums.PayoutStatus.SUCCESS) {
            throw new BizException(HttpStatus.BAD_REQUEST, "当前状态不能退票或置失败：" + payout.getStatus());
        }
        long amount = payout.getNetMinor();
        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit("A-CASH:PLATFORM:" + payout.getCurrency(), "平台备付金",
                Enums.AccountType.ASSET, amount, payout.getCurrency()));
        postings.add(PostingDTO.credit("L-PAYABLE:" + payout.getMerchantNo() + ":" + payout.getCurrency(),
                "商户待结算:" + payout.getMerchantNo(), Enums.AccountType.LIABILITY, amount, payout.getCurrency()));
        ledgerService.post(Enums.LedgerBizType.MERCHANT_PAYOUT, payout.getPayoutNo() + "-REV", postings);

        payout.setStatus(targetStatus);
        String returnReason = reason == null || reason.isBlank() ? "银行退回，未说明原因" : reason;
        payout.setFailReason(returnReason);
        payouts.save(payout);

        // 登记银行退票凭证：改账户重出时要能回答「上一笔为什么被打回、退了多少」
        if (targetStatus == Enums.PayoutStatus.RETURNED) {
            BankReturn bankReturn = new BankReturn();
            bankReturn.setReturnNo(IdGen.next("BRT"));
            bankReturn.setPayoutNo(payout.getPayoutNo());
            bankReturn.setReturnCode("BANK_RETURN");
            bankReturn.setAmountMinor(amount);
            bankReturn.setReturnReason(returnReason);
            bankReturn.setReturnedAt(LocalDateTime.now());
            returns.insert(bankReturn);
        }
        outbox.publish("merchant.payout.reversed", payout.getPayoutNo(),
                String.format("{\"payoutNo\":\"%s\",\"status\":\"%s\"}", payout.getPayoutNo(), targetStatus.name()));
        return payout;
    }

    /**
     * 退票后改账户重出：原单保持 RETURNED 终态（留退票凭证），另起一张新出款单用新账户收。
     *
     * <p>不绕过任何守卫：新单仍须走 create 的起打额/未完成单校验，以及 approve 的对账门禁与复核。
     *
     * @param payoutNo      被退票的原出款单号
     * @param newAccountNo  新的商户收款账号
     * @return 新生成的出款单（CALCULATED）
     */
    @Transactional
    public SettlementPayout reissue(String payoutNo, String newAccountNo) {
        if (newAccountNo == null || newAccountNo.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "重出必须提供新的收款账号");
        }
        SettlementPayout original = load(payoutNo);
        if (original.getStatus() != Enums.PayoutStatus.RETURNED) {
            throw new BizException(HttpStatus.BAD_REQUEST, "只有银行退票的单据可以重出，当前：" + original.getStatus());
        }
        if (returns.findByPayoutNo(payoutNo).isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "缺少银行退票凭证，不能重出：" + payoutNo);
        }
        SettlementPayout fresh = create(original.getMerchantNo(), original.getCurrency());
        fresh.setSettleAccountNo(newAccountNo);
        payouts.save(fresh);
        log.info("payout reissued from={} to={} account={}", payoutNo, fresh.getPayoutNo(), newAccountNo);
        return fresh;
    }

    /** 某出款单的银行退票凭证。 */
    public List<BankReturn> returnsOf(String payoutNo) {
        return returns.findByPayoutNo(payoutNo);
    }

    /** 结算文件：财务导给 ERP / 银行的对账底稿 */
    public String csv(String payoutNo) {
        SettlementPayout payout = load(payoutNo);
        StringBuilder sb = new StringBuilder();
        sb.append("出款单号,").append(payout.getPayoutNo()).append('\n');
        sb.append("商户号,").append(payout.getMerchantNo()).append('\n');
        sb.append("币种,").append(payout.getCurrency()).append('\n');
        sb.append("结算周期,").append(payout.getPeriodStart()).append(" ~ ").append(payout.getPeriodEnd()).append('\n');
        sb.append("状态,").append(payout.getStatus().name()).append('\n');
        sb.append("银行回执,").append(payout.getBankReceiptNo() == null ? "-" : payout.getBankReceiptNo()).append('\n');
        sb.append('\n');
        sb.append("类型,来源单号,业务日期,金额,币种\n");
        for (PayoutItem item : items(payoutNo)) {
            sb.append(item.getSourceType()).append(',')
                    .append(item.getSourceNo()).append(',')
                    .append(item.getBizDate()).append(',')
                    .append(String.format("%.2f", item.getAmountMinor() / 100.0)).append(',')
                    .append(item.getCurrency()).append('\n');
        }
        sb.append('\n');
        sb.append("交易总额,").append(money(payout.getGrossMinor())).append('\n');
        sb.append("渠道费,").append(money(-payout.getFeeMinor())).append('\n');
        sb.append("调账,").append(money(payout.getAdjustMinor())).append('\n');
        sb.append("出款净额,").append(money(payout.getNetMinor())).append('\n');
        return sb.toString();
    }

    private String money(long minor) {
        return String.format("%.2f", minor / 100.0);
    }

    private PayoutItem line(String type, String sourceNo, LocalDate bizDate, long amount, String currency) {
        PayoutItem item = new PayoutItem();
        item.setSourceType(type);
        item.setSourceNo(sourceNo);
        item.setBizDate(bizDate);
        item.setAmountMinor(amount);
        item.setCurrency(currency);
        item.setAmountSettleMinor(amount);
        return item;
    }

    private SettlementPayout load(String payoutNo) {
        return payouts.findByPayoutNo(payoutNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "出款单不存在：" + payoutNo));
    }

    /* ---------------- 结算政策 ---------------- */

    /**
     * 自动打款计划列表。
     */
    public List<PayoutSchedule> schedules() {
        return schedules.findAllByOrderByIdAsc();
    }

    /**
     * 新增或修改自动打款计划。
     */
    @Transactional
    public PayoutSchedule saveSchedule(String scheduleNo, String scope, String scopeRef, String cycleType,
                                       String cutoffTime, long minAmountMinor, String currency, String holidayRule) {
        PayoutSchedule entity = scheduleNo == null || scheduleNo.isBlank()
                ? new PayoutSchedule()
                : schedules.findByScheduleNo(scheduleNo).orElseGet(PayoutSchedule::new);
        if (entity.getId() == null) {
            entity.setScheduleNo(IdGen.next("SCH"));
        }
        entity.setScope(parseEnum(Enums.ScheduleScope.class, scope, Enums.ScheduleScope.GLOBAL, "作用范围"));
        entity.setScopeRef(scopeRef);
        entity.setCycleType(parseEnum(Enums.SettleCycle.class, cycleType, Enums.SettleCycle.T0, "结算周期"));
        entity.setCutoffTime(cutoffTime == null ? "23:59:59" : cutoffTime);
        entity.setMinAmountMinor(Math.max(0, minAmountMinor));
        entity.setCurrency(currency == null ? "*" : currency);
        entity.setHolidayRule(parseEnum(Enums.HolidayRule.class, holidayRule, Enums.HolidayRule.NEXT, "节假日规则"));
        entity.setStatus(Enums.ScheduleStatus.ENABLED);
        return schedules.save(entity);
    }

    /** 对外接口传的是字符串，落库前统一转枚举，非法值直接 400 */
    private <E extends Enum<E>> E parseEnum(Class<E> type, String value, E fallback, String label) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "无效的" + label + "：" + value);
        }
    }

    /**
     * 启用或停用自动打款计划。
     */
    @Transactional
    public PayoutSchedule toggleSchedule(String scheduleNo) {
        PayoutSchedule entity = schedules.findByScheduleNo(scheduleNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "政策不存在：" + scheduleNo));
        entity.setStatus(entity.getStatus() == Enums.ScheduleStatus.ENABLED
                ? Enums.ScheduleStatus.DISABLED : Enums.ScheduleStatus.ENABLED);
        return schedules.save(entity);
    }

    /** 当前生效的全局政策：没有就按 T0、无起打额 */
    public PayoutSchedule currentPolicy() {
        return schedules.findByScopeAndStatusOrderByIdDesc(Enums.ScheduleScope.GLOBAL, Enums.ScheduleStatus.ENABLED)
                .stream()
                .findFirst().orElse(null);
    }

    /** 聚合列在驱动里可能是 BigDecimal，统一按 Number 取长整型 */
    private static long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    /** JDBC 取出的 DATE 可能是 LocalDate 或 java.sql.Date，统一转换 */
    private static LocalDate toDate(Object value) {
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return LocalDate.now();
    }
}
