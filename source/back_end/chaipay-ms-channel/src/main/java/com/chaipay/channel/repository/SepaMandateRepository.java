package com.chaipay.channel.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.channel.entity.SepaMandate;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * SEPA 授权仓储。
 */
public interface SepaMandateRepository extends BaseRepository<SepaMandate> {

    /** 按授权号取。 */
    default Optional<SepaMandate> findByMandateNo(String mandateNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SepaMandate>lambdaQuery()
                .eq(SepaMandate::getMandateNo, mandateNo)));
    }

    /** 某商户的授权，新授权在前。 */
    default List<SepaMandate> findByMerchantNo(String merchantNo) {
        return selectList(Wrappers.<SepaMandate>lambdaQuery()
                .eq(SepaMandate::getMerchantNo, merchantNo)
                .orderByDesc(SepaMandate::getId));
    }

    /** 全部授权，新授权在前。 */
    default List<SepaMandate> findRecent(int limit) {
        return selectList(Wrappers.<SepaMandate>lambdaQuery()
                .orderByDesc(SepaMandate::getId)
                .last("LIMIT " + limit));
    }
}