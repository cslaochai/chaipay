package com.chaipay.merchant.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.merchant.entity.MerchantSettleAccount;

import java.util.List;

/**
 * 商户结算卡仓储。
 */
public interface MerchantSettleAccountRepository extends BaseRepository<MerchantSettleAccount> {

    /** 某商户的全部结算卡，新的排前面。 */
    default List<MerchantSettleAccount> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<MerchantSettleAccount>lambdaQuery()
                .eq(MerchantSettleAccount::getMerchantNo, merchantNo)
                .orderByDesc(MerchantSettleAccount::getId));
    }

    /** 某商户某币种下指定状态的卡，用于判断是否已有在用的卡或在审的申请。 */
    default List<MerchantSettleAccount> findByMerchantNoAndCurrencyAndStatusOrderByIdDesc(
            String merchantNo, String currency, Enums.SettleAccountStatus status) {
        return selectList(Wrappers.<MerchantSettleAccount>lambdaQuery()
                .eq(MerchantSettleAccount::getMerchantNo, merchantNo)
                .eq(MerchantSettleAccount::getCurrency, currency)
                .eq(MerchantSettleAccount::getStatus, status)
                .orderByDesc(MerchantSettleAccount::getId));
    }

    /** 按状态计数，平台首页用来提示「有几张卡等着审」。 */
    default long countByStatus(Enums.SettleAccountStatus status) {
        Long total = selectCount(Wrappers.<MerchantSettleAccount>lambdaQuery()
                .eq(MerchantSettleAccount::getStatus, status));
        return total == null ? 0L : total;
    }
}
