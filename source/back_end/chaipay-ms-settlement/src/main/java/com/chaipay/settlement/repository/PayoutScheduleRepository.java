package com.chaipay.settlement.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.settlement.entity.PayoutSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
/**
 * 自动打款计划仓储：取启用中的计划，供定时任务到点触发。
 */

public interface PayoutScheduleRepository extends JpaRepository<PayoutSchedule, Long> {

    Optional<PayoutSchedule> findByScheduleNo(String scheduleNo);

    List<PayoutSchedule> findAllByOrderByIdAsc();

    /** 生效中的全局政策：跑批与出款都以它为准 */
    List<PayoutSchedule> findByScopeAndStatusOrderByIdDesc(Enums.ScheduleScope scope, Enums.ScheduleStatus status);
}
