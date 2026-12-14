package com.chaipay.settlement.subscription.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.subscription.entity.SubPlan;

import java.util.List;
import java.util.Optional;

/** 订阅套餐仓储。 */
public interface SubPlanRepository extends BaseRepository<SubPlan> {

    /** 按套餐号查。 */
    default Optional<SubPlan> findByPlanNo(String planNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SubPlan>lambdaQuery()
                .eq(SubPlan::getPlanNo, planNo)));
    }

    /** 列表，新的在前。 */
    default List<SubPlan> listRecent(int limit) {
        return selectList(Wrappers.<SubPlan>lambdaQuery()
                .orderByDesc(SubPlan::getId)
                .last("LIMIT " + limit));
    }
}