package com.chaipay.payment.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.payment.entity.RiskEvent;

import java.util.List;

/**
 * 风控事件仓储。
 */
public interface RiskEventRepository extends BaseRepository<RiskEvent> {

    /** 最近 50 条风控事件。 */
    default List<RiskEvent> findTop50ByOrderByIdDesc() {
        return selectList(Wrappers.<RiskEvent>lambdaQuery()
                .orderByDesc(RiskEvent::getId)
                .last("LIMIT 50"));
    }

    /** 全量列表：新事件在前。 */
    default List<RiskEvent> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<RiskEvent>lambdaQuery().orderByDesc(RiskEvent::getId));
    }

    /** 某商户的风控事件。 */
    default List<RiskEvent> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<RiskEvent>lambdaQuery()
                .eq(RiskEvent::getMerchantNo, merchantNo)
                .orderByDesc(RiskEvent::getId));
    }
}
