package com.chaipay.channel.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.channel.entity.ApmProvider;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * 本地支付提供方仓储。
 */
public interface ApmProviderRepository extends BaseRepository<ApmProvider> {

    /** 按编码取。 */
    default Optional<ApmProvider> findByProviderCode(String providerCode) {
        return Optional.ofNullable(selectOne(Wrappers.<ApmProvider>lambdaQuery()
                .eq(ApmProvider::getProviderCode, providerCode)));
    }

    /** 全部，按国家与编码排。 */
    default List<ApmProvider> findAllOrdered() {
        return selectList(Wrappers.<ApmProvider>lambdaQuery()
                .orderByAsc(ApmProvider::getCountryCode)
                .orderByAsc(ApmProvider::getProviderCode));
    }
}