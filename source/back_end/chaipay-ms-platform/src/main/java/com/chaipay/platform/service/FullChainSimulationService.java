package com.chaipay.platform.service;

import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.service.DisputeService;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.service.MerchantService;
import com.chaipay.open.dto.AccountWalletPayDTO;
import com.chaipay.open.dto.ChaipayPrecreateDTO;
import com.chaipay.open.service.AccountService;
import com.chaipay.open.service.AccountSimulationService;
import com.chaipay.open.service.ChaipayGatewayService;
import com.chaipay.open.service.ChaipayService;
import com.chaipay.open.vo.ChaipayTradeVO;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.service.ReconService;
import com.chaipay.settlement.service.SettlementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 全链路铺演：一次调用把「收单 → 退款 → 拒付 → 清算 → 对账 → 商户出款 → 开放平台扫码 → 支付账户」
 * 全部走一遍，每一步都走真实的服务方法，不直接写 SQL。
 *
 * <p>存在意义：空库启动后，运营台的每一页都只有表结构没有数据，演示时得手点半小时。
 * 这里把它变成一个幂等性一般、但可反复执行的剧本：调用一次，各页都有当日真实链路数据。
 *
 * <p>注意几个刻意的顺序：
 * <ul>
 *   <li>清算放在退款/拒付之后，这样批次里的净额能体现「退过款的单」；</li>
 *   <li>对账放在清算之后，渠道对账单里才既有成功也有短款；</li>
 *   <li>开放平台最后跑，通知回调打的是本机 notify 地址，得等前面的事务都提交完。</li>
 * </ul>
 */
@Service
public class FullChainSimulationService {

    private static final Logger log = LoggerFactory.getLogger(FullChainSimulationService.class);

    private final SimulationService traffic;
    private final PaymentService paymentService;
    private final SettlementService settlementService;
    private final ReconService reconService;
    private final DisputeService disputeService;
    private final ChaipayService chaipayService;
    private final ChaipayGatewayService gatewayService;
    private final AccountSimulationService accountSimulation;
    private final AccountService accountService;
    private final MerchantService merchantService;

    public FullChainSimulationService(SimulationService traffic, PaymentService paymentService,
                                      SettlementService settlementService, ReconService reconService,
                                      DisputeService disputeService, ChaipayService chaipayService,
                                      ChaipayGatewayService gatewayService,
                                      AccountSimulationService accountSimulation,
                                      AccountService accountService, MerchantService merchantService) {
        this.traffic = traffic;
        this.paymentService = paymentService;
        this.settlementService = settlementService;
        this.reconService = reconService;
        this.disputeService = disputeService;
        this.chaipayService = chaipayService;
        this.gatewayService = gatewayService;
        this.accountSimulation = accountSimulation;
        this.accountService = accountService;
        this.merchantService = merchantService;
    }

    /**
     * 一键造全链路数据：商户、通道、支付、网关交易与结算。
     */
    public Map<String, Object> bootstrap(int paymentCount, int chaipayCount) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("scene", "full-chain");
        summary.put("date", LocalDate.now().toString());

        summary.put("traffic", traffic.generate(Math.max(8, paymentCount), null));
        summary.put("refunds", runRefunds());
        summary.put("disputes", runDisputes());
        summary.put("settlement", runSettlement());
        summary.put("payouts", runPayouts());
        summary.put("recon", runRecon());
        summary.put("chaipay", runChaipay(Math.max(2, chaipayCount)));
        summary.put("wallet", runWallet());

        log.info("full-chain bootstrap done summary={}", summary);
        return summary;
    }

    // ---------------------------------------------------------------- 退款

    private Map<String, Object> runRefunds() {
        List<PaymentIntent> captured = paymentService.list(null, "CAPTURED", 200);
        int ok = 0;
        int failed = 0;
        for (int i = 0; i < Math.min(6, captured.size()); i++) {
            PaymentIntent intent = captured.get(i);
            // 偶数整单退、奇数退一半：两种退款在账本上的冲回方式不一样，页面上都要有样本
            long amount = (i % 2 == 0)
                    ? intent.getAmountMinor()
                    : Math.max(1, intent.getAmountMinor() / 2);
            try {
                paymentService.refund(intent.getIntentNo(), amount, i % 2 == 0 ? "整单退款" : "部分退款");
                ok++;
            } catch (Exception e) {
                failed++;
                log.warn("bootstrap refund failed intentNo={} err={}", intent.getIntentNo(), e.getMessage());
            }
        }
        return Map.of("attempted", Math.min(6, captured.size()), "ok", ok, "failed", failed);
    }

    // ---------------------------------------------------------------- 拒付

    private Map<String, Object> runDisputes() {
        List<PaymentIntent> captured = paymentService.list(null, "CAPTURED", 200);
        int opened = 0;
        int failed = 0;
        // 从最新往前挑，避开前面刚退过款的那几笔
        for (int i = captured.size() - 1; i >= 0 && opened < 4; i--) {
            PaymentIntent intent = captured.get(i);
            try {
                Dispute dispute = disputeService.open(intent.getIntentNo(), "4855");
                switch (opened) {
                    case 1 -> disputeService.submitEvidence(dispute.getDisputeNo(), "已提交签购单与物流签收凭证");
                    case 2 -> disputeService.resolve(dispute.getDisputeNo(), true);
                    case 3 -> disputeService.resolve(dispute.getDisputeNo(), false);
                    default -> { /* 第一笔留在待举证，页面上要看得到「开案中」 */ }
                }
                opened++;
            } catch (Exception e) {
                failed++;
                log.warn("bootstrap dispute failed intentNo={} err={}", intent.getIntentNo(), e.getMessage());
            }
        }
        return Map.of("opened", opened, "failed", failed);
    }

    // ---------------------------------------------------------------- 清算

    private Map<String, Object> runSettlement() {
        try {
            List<SettlementBatch> batches = settlementService.run(LocalDate.now());
            return Map.of("batches", batches.size(),
                    "netMinor", batches.stream().mapToLong(SettlementBatch::getNetMinor).sum());
        } catch (Exception e) {
            log.warn("bootstrap settlement skipped: {}", e.getMessage());
            return Map.of("batches", 0, "skipped", e.getMessage());
        }
    }

    private Map<String, Object> runPayouts() {
        int ok = 0;
        long paidMinor = 0;
        for (Merchant merchant : merchantService.list()) {
            try {
                SettlementService.PayoutResult result = settlementService
                        .payout(merchant.getMerchantNo(), merchant.getSettlementCurrency());
                ok++;
                paidMinor += result.amountMinor();
            } catch (Exception e) {
                // 没有待结算余额就是正常情况，不当失败
                log.debug("bootstrap payout skipped merchant={} reason={}", merchant.getMerchantNo(), e.getMessage());
            }
        }
        return Map.of("ok", ok, "paidMinor", paidMinor);
    }

    private Map<String, Object> runRecon() {
        try {
            ReconService.Summary summary = reconService.run(LocalDate.now());
            return Map.of("internal", summary.internalCount(),
                    "matched", summary.matched(),
                    "amountMismatch", summary.amountMismatch(),
                    "missingInChannel", summary.missingInChannel(),
                    "missingInternal", summary.missingInternal());
        } catch (Exception e) {
            log.warn("bootstrap recon skipped: {}", e.getMessage());
            return Map.of("skipped", e.getMessage());
        }
    }

    // ---------------------------------------------------------------- 开放平台

    /**
     * 扫一批码：建单 → 买家付款 → 平台回调 → 部分退款 / 关单。
     * 这一步和 HIS 收费台走的是同一套 /openapi/chaipay 协议，只是发起方从 HIS 换成铺演脚本。
     */
    private Map<String, Object> runChaipay(int count) {
        Merchant merchant = merchantService.require("MERCN0001");
        String runTag = String.valueOf(System.currentTimeMillis());
        List<ChaipayTradeVO> created = new ArrayList<>();
        int failed = 0;

        for (int i = 0; i < count; i++) {
            try {
                ChaipayTradeVO trade = chaipayService.precreate(new ChaipayPrecreateDTO(
                        merchant.getMerchantNo(), "FC" + runTag + i,
                        (long) (i + 1) * 1800, "CNY", "CN", "门诊缴费"));
                created.add(trade);
            } catch (Exception e) {
                failed++;
                log.warn("bootstrap precreate failed idx={} err={}", i, e.getMessage());
            }
        }

        int paid = 0;
        int closed = 0;
        int refunded = 0;
        for (int i = 0; i < created.size(); i++) {
            ChaipayTradeVO trade = created.get(i);
            try {
                if (i == created.size() - 1) {
                    chaipayService.close(trade.intentNo());
                    closed++;
                    continue;
                }
                gatewayService.fastpay(trade.tradeNo(), "2088fc" + i);
                paid++;
            } catch (Exception e) {
                failed++;
                log.warn("bootstrap fastpay/close failed tradeNo={} err={}", trade.tradeNo(), e.getMessage());
            }
        }

        // 通知是异步推的，这里主动推一轮，让回调有数据；推不出去就退回查单补账
        try {
            gatewayService.dispatchNotifications();
        } catch (Exception e) {
            log.warn("bootstrap notify dispatch failed: {}", e.getMessage());
        }
        for (ChaipayTradeVO trade : created) {
            if (!"CAPTURED".equals(trade.intentStatus()) && trade.status().endsWith("SUCCESS")) {
                try {
                    chaipayService.query(trade.intentNo());
                } catch (Exception e) {
                    log.warn("bootstrap query-apply failed intentNo={} err={}", trade.intentNo(), e.getMessage());
                }
            }
        }

        // 付成功的单里退一笔，收银台/对账单页面上才有退款记录
        for (ChaipayTradeVO trade : created) {
            if ("CAPTURED".equals(chaipayService.detail(trade.intentNo()).intentStatus())) {
                try {
                    chaipayService.refund(trade.intentNo(), Math.max(1, trade.amountMinor() / 2), "患者退费");
                    refunded++;
                    break;
                } catch (Exception e) {
                    log.warn("bootstrap chaipay refund failed intentNo={} err={}", trade.intentNo(), e.getMessage());
                }
            }
        }

        return Map.of("created", created.size(), "paid", paid, "closed", closed, "failed", failed);
    }

    // ---------------------------------------------------------------- 支付账户

    private Map<String, Object> runWallet() {
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            Map<String, Object> seed = accountSimulation.seed(4, 30_000);
            out.put("seed", seed);
            Object accounts = seed.get("accounts");
            if (accounts instanceof List<?> list && !list.isEmpty()) {
                String first = String.valueOf(list.getFirst());
                String accountNo = first.split("/")[0];
                AccountWalletPayDTO pay = new AccountWalletPayDTO(accountNo,
                        "FC-PAY-" + System.currentTimeMillis(), 3800, "门诊缴费（余额支付）");
                out.put("walletPay", accountService.pay(pay).status());
            }
        } catch (Exception e) {
            log.warn("bootstrap wallet seed failed: {}", e.getMessage());
            out.put("seedError", e.getMessage());
        }
        try {
            out.put("withdraw", accountSimulation.withdrawOk(5000));
        } catch (Exception e) {
            log.warn("bootstrap withdraw scenario failed: {}", e.getMessage());
            out.put("withdrawError", e.getMessage());
        }
        return out;
    }
}
