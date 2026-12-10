package com.chaipay.settlement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayoutScheduleRepository extends JpaRepository<PayoutSchedule, Long> {

    Optional<PayoutSchedule> findByScheduleNo(String scheduleNo);

    List<PayoutSchedule> findAllByOrderByIdAsc();

    /** 生效中的全局政策：跑批与出款都以它为准 */
    List<PayoutSchedule> findByScopeAndStatusOrderByIdDesc(String scope, String status);
}
