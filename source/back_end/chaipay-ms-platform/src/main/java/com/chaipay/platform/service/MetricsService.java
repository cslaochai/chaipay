package com.chaipay.platform.service;

import com.chaipay.channel.service.ChannelService;
import com.chaipay.common.enums.Enums;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.merchant.repository.MerchantSettleAccountRepository;
import com.chaipay.payment.entity.PaymentAttempt;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentAttemptRepository;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.payment.repository.RefundRepository;
import com.chaipay.settlement.service.ReconService;
import com.chaipay.settlement.service.SettlementService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
/**
 * 看板指标服务：从交易、账户、结算、风险各域实时聚合出总览数据，不做预计算落表。
 */

@Service
public class MetricsService {

    private final PaymentIntentRepository intents;
    private final PaymentAttemptRepository attempts;
    private final ChannelService channelService;
    private final ReconService reconService;
    private final LedgerService ledgerService;
    private final SettlementService settlementService;
    private final RefundRepository refunds;
    private final MerchantSettleAccountRepository settleAccounts;

    public MetricsService(PaymentIntentRepository intents, PaymentAttemptRepository attempts,
                          ChannelService channelService, ReconService reconService, LedgerService ledgerService,
                          SettlementService settlementService, RefundRepository refunds,
                          MerchantSettleAccountRepository settleAccounts) {
        this.intents = intents;
        this.attempts = attempts;
        this.channelService = channelService;
        this.reconService = reconService;
        this.ledgerService = ledgerService;
        this.settlementService = settlementService;
        this.refunds = refunds;
        this.settleAccounts = settleAccounts;
    }

    /**
     * 实时汇总看板指标。
     */
    public Overview overview() {
        LocalDate today = LocalDate.now();

        List<PaymentIntent> captured = intents.findByStatusOrderByIdDesc(Enums.PaymentStatus.CAPTURED);
        List<PaymentIntent> capturedToday = captured.stream()
                .filter(i -> i.getCapturedAt() != null && i.getCapturedAt().toLocalDate().equals(today))
                .toList();

        Map<String, long[]> volumeMap = new LinkedHashMap<>();
        for (PaymentIntent intent : capturedToday) {
            long[] bucket = volumeMap.computeIfAbsent(intent.getSettleCurrency(), k -> new long[2]);
            bucket[0] += intent.getSettleAmountMinor();
            bucket[1] += 1;
        }
        List<CurrencyVolume> volumes = new ArrayList<>();
        volumeMap.forEach((currency, bucket) -> volumes.add(new CurrencyVolume(currency, bucket[0], bucket[1])));

        List<PaymentAttempt> todayAttempts = attempts.findByCreatedAtBetweenOrderByIdAsc(
                today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        long succeeded = todayAttempts.stream().filter(a -> a.getStatus() == Enums.AttemptStatus.SUCCEEDED).count();
        double successRate = todayAttempts.isEmpty() ? 0.0 : (double) succeeded / todayAttempts.size();

        List<ChannelSnapshot> channels = channelService.list().stream()
                .map(c -> new ChannelSnapshot(c.getCode(), c.getName(), c.getStatus().name(), c.getAuthRate(),
                        c.getCostBps(), c.getPriority(), c.isCircuitOpen()))
                .toList();

        boolean ledgerBalanced = ledgerService.trialBalance().stream().allMatch(LedgerService.TrialBalanceRow::balanced);

        // 平台欠商户多少：账本 L-PAYABLE 各币种余额，商户首页与运营总览用同一个口径
        Map<String, Long> payableMap = new LinkedHashMap<>();
        for (SettlementService.PayableRow row : settlementService.payables()) {
            payableMap.merge(row.currency(), row.payableMinor(), Long::sum);
        }
        List<CurrencyVolume> pendingPayables = new ArrayList<>();
        payableMap.forEach((currency, amount) -> pendingPayables.add(new CurrencyVolume(currency, amount, 0)));

        long refundedToday = refunds.findAll().stream()
                .filter(r -> r.getCreatedAt() != null && r.getCreatedAt().toLocalDate().equals(today))
                .count();

        return new Overview(capturedToday.size(), volumes, todayAttempts.size(), successRate,
                attempts.countByStatusAndCreatedAtAfter(Enums.AttemptStatus.TIMEOUT_UNKNOWN, today.atStartOfDay()),
                reconService.openExceptionCount(), refundedToday, pendingPayables,
                settleAccounts.countByStatus(Enums.SettleAccountStatus.PENDING),
                ledgerBalanced, channels,
                intents.findAllByOrderByIdDesc().stream().limit(10).toList());
    }

    public record CurrencyVolume(String currency, long amountMinor, long count) {
    }

    public record ChannelSnapshot(String code, String name, String status, double authRate,
                                  int costBps, int priority, boolean circuitOpen) {
    }

    public record Overview(long capturedCountToday, List<CurrencyVolume> volumes, int attemptCountToday,
                           double successRate, long pendingUnknown, long reconOpenExceptions,
                           long refundedToday, List<CurrencyVolume> pendingPayables,
                           long pendingSettleCards,
                           boolean ledgerBalanced, List<ChannelSnapshot> channels,
                           List<PaymentIntent> recentIntents) {
    }
}


