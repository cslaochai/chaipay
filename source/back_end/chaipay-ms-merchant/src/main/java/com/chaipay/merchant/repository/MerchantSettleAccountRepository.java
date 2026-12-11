package com.chaipay.merchant.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.merchant.entity.MerchantSettleAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 商户结算卡仓储。
 */
public interface MerchantSettleAccountRepository extends JpaRepository<MerchantSettleAccount, Long> {

    /** 某商户的全部结算卡，新的排前面。 */
    List<MerchantSettleAccount> findByMerchantNoOrderByIdDesc(String merchantNo);

    /** 某商户某币种下指定状态的卡，用于判断是否已有在用的卡或在审的申请。 */
    List<MerchantSettleAccount> findByMerchantNoAndCurrencyAndStatusOrderByIdDesc(
            String merchantNo, String currency, Enums.SettleAccountStatus status);

    /** 按状态计数，平台首页用来提示「有几张卡等着审」。 */
    long countByStatus(Enums.SettleAccountStatus status);
}