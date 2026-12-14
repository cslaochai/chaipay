package com.chaipay.channel.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.channel.entity.ApmMethod;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * 本地支付方式仓储。
 */
public interface ApmMethodRepository extends BaseRepository<ApmMethod> {

    /** 按方式编码取。 */
    default Optional<ApmMethod> findByMethodCode(String methodCode) {
        return Optional.ofNullable(selectOne(Wrappers.<ApmMethod>lambdaQuery()
                .eq(ApmMethod::getMethodCode, methodCode)));
    }

    /** 某币种下启用的方式。 */
    default List<ApmMethod> findActiveByCurrency(String currency) {
        return selectList(Wrappers.<ApmMethod>lambdaQuery()
                .eq(ApmMethod::getStatus, "ACTIVE")
                .eq(currency != null && !currency.isBlank(), ApmMethod::getCurrency, currency)
                .orderByAsc(ApmMethod::getMethodCode));
    }

    /** 全部方式，按编码排。 */
    default List<ApmMethod> findAllOrdered() {
        return selectList(Wrappers.<ApmMethod>lambdaQuery().orderByAsc(ApmMethod::getMethodCode));
    }
}