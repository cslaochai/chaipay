package com.chaipay.outbox;

import com.chaipay.common.enums.Enums;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 外盒事件仓储：轮询投递与后台补偿都从这里取数。
 */
public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    /** 取待投递事件：按主键升序，保证同一业务单的事件不乱序。 */
    List<OutboxEvent> findTop20ByStatusOrderByIdAsc(Enums.OutboxStatus status);

    /** 后台列表：最近 50 条，倒序。 */
    List<OutboxEvent> findTop50ByOrderByIdDesc();

    /** 按事件号查询，用于人工重投。 */
    Optional<OutboxEvent> findByEventId(String eventId);
}