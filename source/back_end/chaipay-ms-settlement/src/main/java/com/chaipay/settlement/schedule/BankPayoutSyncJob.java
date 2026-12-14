package com.chaipay.settlement.schedule;

import com.chaipay.channel.chaibank.ChaiBankDtos.BankPayout;
import com.chaipay.channel.chaibank.ChaiBankService;
import com.chaipay.common.enums.Enums;
import com.chaipay.settlement.entity.SettlementPayout;
import com.chaipay.settlement.repository.SettlementPayoutRepository;
import com.chaipay.settlement.service.PayoutService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 出款结果回传：把银行侧的 SUCCESS / RETURNED 拉回来，落到平台出款单上。
 *
 * <p>银行是异步到账的，平台不能"提交即成功"，只能轮询收敛；
 * 每 5 秒扫一遍在途单，只有拿到明确终态才动状态，查不到就等下一轮。
 */
@Component
public class BankPayoutSyncJob {

    private static final Logger log = LoggerFactory.getLogger(BankPayoutSyncJob.class);

    private final SettlementPayoutRepository payouts;
    private final PayoutService payoutService;
    private final ChaiBankService chaiBank;
    private final com.chaipay.settlement.service.ReasonCodeService reasonCodes;
    /** 银行侧查不到的历史单，记下来不再每 5 秒打一次 warn。 */
    private final java.util.Set<String> unknownAtBank = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public BankPayoutSyncJob(SettlementPayoutRepository payouts, PayoutService payoutService, ChaiBankService chaiBank,
                             com.chaipay.settlement.service.ReasonCodeService reasonCodes) {
        this.payouts = payouts;
        this.payoutService = payoutService;
        this.chaiBank = chaiBank;
        this.reasonCodes = reasonCodes;
    }

    /** 扫在途出款单，按银行状态收敛。 */
    @Scheduled(fixedDelay = 5000, initialDelay = 15000)
    public void sync() {
        if (!chaiBank.enabled()) {
            return;
        }
        List<SettlementPayout> pending = payouts.findByStatusOrderByIdAsc(Enums.PayoutStatus.SUBMITTED.name());
        for (SettlementPayout payout : pending) {
            if (unknownAtBank.contains(payout.getPayoutNo())) {
                continue;
            }
            try {
                reconcile(payout);
            } catch (RuntimeException e) {
                // 单笔失败不影响后面的单子，日志留痕即可
                log.warn("bank payout sync failed no={} reason={}", payout.getPayoutNo(), e.getMessage());
            }
        }
    }

    /** 单笔收敛：SUCCESS 置成功，RETURNED 走退票记账。 */
    private void reconcile(SettlementPayout payout) {
        BankPayout bank = chaiBank.payoutStatus(payout.getPayoutNo());
        if (bank == null || bank.status() == null) {
            // 银行没有这张单：要么是接入前的历史数据，要么被人工清理，记一次就够了
            if (unknownAtBank.add(payout.getPayoutNo())) {
                log.warn("bank payout not found, skip future polls no={}", payout.getPayoutNo());
            }
            return;
        }
        if ("SUCCESS".equals(bank.status())) {
            payoutService.complete(payout.getPayoutNo(), bank.receiptNo());
            log.info("bank payout success no={} receipt={}", payout.getPayoutNo(), bank.receiptNo());
        } else if ("RETURNED".equals(bank.status())) {
            // 银行只给 R01 这种原始码，落库前翻成平台口径，运营才看得懂
            String reason = bank.failCode() == null ? bank.failReason()
                    : reasonCodes.describe("CHAIBANK", bank.failCode())
                      + (bank.failReason() == null ? "" : "（" + bank.failReason() + "）");
            payoutService.reverse(payout.getPayoutNo(), Enums.PayoutStatus.RETURNED, reason);
            log.info("bank payout returned no={} code={}", payout.getPayoutNo(), bank.failCode());
        }
    }
}