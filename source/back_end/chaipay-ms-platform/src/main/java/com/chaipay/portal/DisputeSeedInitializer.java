package com.chaipay.portal;

import com.chaipay.common.enums.Enums;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentIntentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 拒付案件铺底：给演示商户放两笔真实可操作的争议单。
 *
 * <p>不铺底的话，商户端「拒付与争议」永远是空表，举证和接受拒付都无从演示。
 * 只在一个案件都没有时执行，重复启动不会叠加。
 */
@Component
@Order(43)
public class DisputeSeedInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DisputeSeedInitializer.class);

    private static final String DEMO_MERCHANT = "MERUS0001";

    private final DisputeRepository disputes;
    private final PaymentIntentRepository intents;

    public DisputeSeedInitializer(DisputeRepository disputes, PaymentIntentRepository intents) {
        this.disputes = disputes;
        this.intents = intents;
    }

    @Override
    public void run(String... args) {
        long existing = disputes.count();
        if (existing > 0) {
            log.info("DISPUTE_SEED skip, existing={}", existing);
            return;
        }
        List<PaymentIntent> candidates = intents.findByMerchantNoOrderByIdDesc(DEMO_MERCHANT).stream()
                .filter(p -> p.getStatus() == Enums.PaymentStatus.CAPTURED)
                .limit(2)
                .toList();
        log.info("DISPUTE_SEED merchant={} candidates={}", DEMO_MERCHANT, candidates.size());
        if (candidates.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < candidates.size(); i++) {
            PaymentIntent p = candidates.get(i);
            Dispute d = new Dispute();
            d.setDisputeNo("DSP" + now.minusDays(2).format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"))
                    + String.format("%05d", 1201 + i));
            d.setIntentNo(p.getIntentNo());
            d.setMerchantNo(p.getMerchantNo());
            d.setAmountMinor(p.getAmountMinor());
            d.setCurrency(p.getCurrency());
            d.setReasonCode(i == 0 ? "10.4" : "13.1");
            d.setStatus(Enums.DisputeStatus.CHARGEBACK_OPENED);
            d.setEvidenceDeadline(now.plusDays(i == 0 ? 5 : 8));
            d.setOpenedAt(now.minusDays(2));
            d.setNote(i == 0 ? "持卡人主张未授权交易（欺诈）" : "持卡人主张未收到货");
            disputes.save(d);
        }
        log.info("拒付案件铺底完成 {} 笔，商户 {}", candidates.size(), DEMO_MERCHANT);
    }
}