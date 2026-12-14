package com.chaipay.settlement.subscription.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.subscription.entity.SubCharge;

import java.util.List;

/** 订阅扣款单仓储。 */
public interface SubChargeRepository extends BaseRepository<SubCharge> {

    /** 某授权下的扣款记录，新的在前。 */
    default List<SubCharge> listByMandate(String mandateNo, int limit) {
        return selectList(Wrappers.<SubCharge>lambdaQuery()
                .eq(SubCharge::getMandateNo, mandateNo)
                .orderByDesc(SubCharge::getId)
                .last("LIMIT " + limit));
    }

    /** 最近扣款记录。 */
    default List<SubCharge> listRecent(int limit) {
        return selectList(Wrappers.<SubCharge>lambdaQuery()
                .orderByDesc(SubCharge::getId)
                .last("LIMIT " + limit));
    }
}