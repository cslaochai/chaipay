package com.chaipay.portal;

import com.chaipay.common.enums.Enums;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.entity.MerchantSettleAccount;
import com.chaipay.merchant.repository.MerchantRepository;
import com.chaipay.merchant.repository.MerchantSettleAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 商户开发者凭据与结算卡的幂等铺底。
 *
 * <p>主流机构在商户开通时就分配应用号/密钥，并绑定一个默认结算卡，商户登录后「开发者设置」
 * 与「结算账户」都有内容可看。这里只补空缺，不覆盖已有值。
 */
@Component
@Order(42)
public class MerchantProfileInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(MerchantProfileInitializer.class);

    private final MerchantRepository merchants;
    private final MerchantSettleAccountRepository settleAccounts;

    public MerchantProfileInitializer(MerchantRepository merchants,
                                      MerchantSettleAccountRepository settleAccounts) {
        this.merchants = merchants;
        this.settleAccounts = settleAccounts;
    }

    @Override
    public void run(String... args) {
        int patched = 0;
        for (Merchant m : merchants.findAll()) {
            boolean changed = false;
            if (m.getAppId() == null || m.getAppId().isBlank()) {
                m.setAppId("APP" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase());
                changed = true;
            }
            if (m.getApiSecret() == null || m.getApiSecret().isBlank()) {
                m.setApiSecret("sk_live_" + UUID.randomUUID().toString().replace("-", ""));
                changed = true;
            }
            // 结算设置三列是后加的，老库升级后是 NULL：补成默认口径 T+1、自动打款、无起结额
            if (m.getSettleCycle() == null || m.getSettleCycle().isBlank()) {
                m.setSettleCycle("T1");
                changed = true;
            }
            if (m.getAutoPayout() == null) {
                m.setAutoPayout(true);
                changed = true;
            }
            if (changed) {
                merchants.save(m);
                patched++;
            }
            seedSettleAccount(m);
        }
        if (patched > 0) {
            log.info("商户开发者凭据已补齐 {} 个", patched);
        }
    }

    /** 没有生效结算卡的商户，补一张默认卡，避免商户账户页空白。 */
    private void seedSettleAccount(Merchant m) {
        List<MerchantSettleAccount> active = settleAccounts
                .findByMerchantNoAndCurrencyAndStatusOrderByIdDesc(
                        m.getMerchantNo(), m.getSettlementCurrency(), Enums.SettleAccountStatus.ACTIVE);
        if (!active.isEmpty()) {
            return;
        }
        MerchantSettleAccount card = new MerchantSettleAccount();
        card.setMerchantNo(m.getMerchantNo());
        card.setCurrency(m.getSettlementCurrency());
        card.setBankName(bankOf(m.getCountry()));
        card.setAccountName(m.getName());
        card.setAccountNo("62" + String.format("%014d", Math.abs(UUID.randomUUID().getMostSignificantBits()) % 100000000000000L));
        card.setBankCountry(m.getCountry());
        card.setStatus(Enums.SettleAccountStatus.ACTIVE);
        card.setSubmittedBy("system");
        card.setReviewNote("开户时由平台录入的默认结算卡");
        card.setReviewedBy("system");
        card.setReviewedAt(LocalDateTime.now());
        settleAccounts.save(card);
    }

    /** 按国家给个像样的银行名，纯展示用。 */
    private String bankOf(String country) {
        return switch (country == null ? "" : country) {
            case "US" -> "JPMorgan Chase Bank, N.A.";
            case "SG" -> "DBS Bank Ltd.";
            case "HK" -> "HSBC Hong Kong";
            case "GB" -> "Barclays Bank PLC";
            case "CN" -> "中国银行";
            case "JP" -> "三菱UFJ银行";
            default -> "Citibank, N.A.";
        };
    }
}