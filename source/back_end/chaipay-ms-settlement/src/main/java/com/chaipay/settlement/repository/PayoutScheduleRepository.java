package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.PayoutSchedule;

import java.util.List;
import java.util.Optional;

/**
 * 自动打款计划仓储：取启用中的计划，供定时任务到点触发。
 */
public interface PayoutScheduleRepository extends BaseRepository<PayoutSchedule> {

    /** 按计划号查询。 */
    default Optional<PayoutSchedule> findByScheduleNo(String scheduleNo) {
        return Optional.ofNullable(selectOne(Wrappers.<PayoutSchedule>lambdaQuery()
                .eq(PayoutSchedule::getScheduleNo, scheduleNo)));
    }

    /** 全部计划，按主键升序。 */
    default List<PayoutSchedule> findAllByOrderByIdAsc() {
        return selectList(Wrappers.<PayoutSchedule>lambdaQuery().orderByAsc(PayoutSchedule::getId));
    }

    /** 生效中的全局政策：跑批与出款都以它为准 */
    default List<PayoutSchedule> findByScopeAndStatusOrderByIdDesc(Enums.ScheduleScope scope,
                                                                 Enums.ScheduleStatus status) {
        return selectList(Wrappers.<PayoutSchedule>lambdaQuery()
                .eq(PayoutSchedule::getScope, scope)
                .eq(PayoutSchedule::getStatus, status)
                .orderByDesc(PayoutSchedule::getId));
    }
}
