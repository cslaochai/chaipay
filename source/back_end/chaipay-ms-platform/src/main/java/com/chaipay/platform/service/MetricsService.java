package com.chaipay.platform.service;

import com.chaipay.channel.service.ChannelService;
import com.chaipay.common.enums.Enums;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.merchant.repository.MerchantSettleAccountRepository;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentAttemptRepository;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.payment.repository.RefundRepository;
import com.chaipay.settlement.service.ReconService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 看板指标服务：从交易、账户、结算、风险各域聚合出总览数据。
 *
 * <p>看板 60 秒刷一次，所有统计都在库里聚合完再返回：计数走 COUNT，金额走 SUM/GROUP BY，
 * 最近交易走 LIMIT。不把当天上万行交易、几千个待结算科目拉进内存再过滤——
 * 早期版本就是这么写的，一次总览要九秒，其中六秒耗在逐科目算余额的 N+1 上。
 */
@Service
public class MetricsService {

    private static final int RECENT_LIMIT = 10;

    private final PaymentIntentRepository intents;
    private final PaymentAttemptRepository attempts;
    private final ChannelService channelService;
    private final ReconService reconService;
    private final LedgerService ledgerService;
    private final RefundRepository refunds;
    private final MerchantSettleAccountRepository settleAccounts;

    public MetricsService(PaymentIntentRepository intents, PaymentAttemptRepository attempts,
                          ChannelService channelService, ReconService reconService, LedgerService ledgerService,
                          RefundRepository refunds, MerchantSettleAccountRepository settleAccounts) {
        this.intents = intents;
        this.attempts = attempts;
        this.channelService = channelService;
        this.reconService = reconService;
        this.ledgerService = ledgerService;
        this.refunds = refunds;
        this.settleAccounts = settleAccounts;
    }

    /**
     * 汇总看板指标。今日口径为自然日（服务器时区）。
     */
    public Overview overview() {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = today.plusDays(1).atStartOfDay();

        long capturedCountToday = intents.countCapturedSince(dayStart);

        List<CurrencyVolume> volumes = new ArrayList<>();
        for (Map<String, Object> row : intents.volumesCapturedSince(dayStart)) {
            volumes.add(new CurrencyVolume(String.valueOf(row.get("currency")),
                    ((Number) row.get("amountMinor")).longValue(),
                    ((Number) row.get("txCount")).longValue()));
        }

        // 成功率分子分母同一条 SQL 出，避免两次查询之间落进新尝试把比率算成大于 1
        Map<String, Object> attemptSummary = attempts.summarizeBetween(dayStart, dayEnd);
        long attemptCountToday = number(attemptSummary.get("total"));
        long succeeded = number(attemptSummary.get("succeeded"));
        double successRate = attemptCountToday == 0 ? 0.0 : (double) succeeded / attemptCountToday;

        List<ChannelSnapshot> channels = channelService.list().stream()
                .map(c -> new ChannelSnapshot(c.getCode(), c.getName(), c.getStatus().name(), c.getAuthRate(),
                        c.getCostBps(), c.getPriority(), c.isCircuitOpen()))
                .toList();

        boolean ledgerBalanced = ledgerService.trialBalance().stream().allMatch(LedgerService.TrialBalanceRow::balanced);

        // 平台欠商户多少：L-PAYABLE 在库里按币种一次聚合，金额与户数同源
        List<CurrencyVolume> pendingPayables = ledgerService.payableByCurrency().stream()
                .map(p -> new CurrencyVolume(p.currency(), p.payableMinor(), p.accountCount()))
                .toList();

        long refundedToday = refunds.countCreatedBetween(dayStart, dayEnd);

        return new Overview(capturedCountToday, volumes, attemptCountToday, successRate,
                attempts.countByStatusAndCreatedAtAfter(Enums.AttemptStatus.TIMEOUT_UNKNOWN, dayStart),
                reconService.openExceptionCount(), refundedToday, pendingPayables,
                settleAccounts.countByStatus(Enums.SettleAccountStatus.PENDING),
                ledgerBalanced, channels, intents.findRecent(RECENT_LIMIT));
    }

    private long number(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }

    /**
     * 币种维度金额：count 在交易额里是笔数，在待结算里是商户科目数。
     */
    public record CurrencyVolume(String currency, long amountMinor, long count) {
    }

    public record ChannelSnapshot(String code, String name, String status, double authRate,
                                  int costBps, int priority, boolean circuitOpen) {
    }

    public record Overview(long capturedCountToday, List<CurrencyVolume> volumes, long attemptCountToday,
                           double successRate, long pendingUnknown, long reconOpenExceptions,
                           long refundedToday, List<CurrencyVolume> pendingPayables,
                           long pendingSettleCards,
                           boolean ledgerBalanced, List<ChannelSnapshot> channels,
                           List<PaymentIntent> recentIntents) {
    }
}