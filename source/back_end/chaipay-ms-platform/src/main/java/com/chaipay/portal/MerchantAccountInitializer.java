package com.chaipay.portal;

import com.chaipay.common.enums.Enums;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.repository.MerchantRepository;
import com.chaipay.open.wallet.account.dto.AccountOpenDTO;
import com.chaipay.open.wallet.account.service.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商户结算账户的幂等开户。
 *
 * <p>主流机构在商户进件通过时就同步开好结算账户，商户登录后看到的是「我这个户里有多少钱」，
 * 不是「系统里还没有我的账户」。这里按结算币种给每个在用商户补一个 MERCHANT 支付账户，
 * 已存在的跳过（{@link AccountService#open} 本身幂等），不会覆盖余额。
 *
 * <p>余额的真相仍在账本：待结算看 L-PAYABLE 科目，已打款看 MERCHANT_PAYOUT 分录；
 * pay_account 只承担「账户存在 + 可用/冻结」这一层。
 */
@Component
@Order(41)
public class MerchantAccountInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(MerchantAccountInitializer.class);

    private final MerchantRepository merchants;
    private final AccountService accountService;

    public MerchantAccountInitializer(MerchantRepository merchants, AccountService accountService) {
        this.merchants = merchants;
        this.accountService = accountService;
    }

    @Override
    public void run(String... args) {
        Set<String> existing = accountService.list("MERCHANT").stream()
                .map(a -> a.getOwnerId() + ":" + a.getCurrency())
                .collect(Collectors.toSet());
        int opened = 0;
        for (Merchant m : merchants.findAll()) {
            if (m.getStatus() != Enums.MerchantStatus.ACTIVE) {
                continue;
            }
            if (existing.contains(m.getMerchantNo() + ":" + m.getSettlementCurrency())) {
                continue;
            }
            accountService.open(new AccountOpenDTO("MERCHANT", m.getMerchantNo(), m.getName(),
                    m.getSettlementCurrency(), null, null));
            opened++;
        }
        if (opened > 0) {
            log.info("商户结算账户已补齐 {} 个", opened);
        }
    }
}