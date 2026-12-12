package com.chaipay.outbox;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * 外盒事件仓储：轮询投递与后台补偿都从这里取数。
 */
public interface OutboxRepository extends BaseRepository<OutboxEvent> {

    /** 取待投递事件：按主键升序，保证同一业务单的事件不乱序。 */
    default List<OutboxEvent> findTop20ByStatusOrderByIdAsc(Enums.OutboxStatus status) {
        return selectList(Wrappers.<OutboxEvent>lambdaQuery()
                .eq(OutboxEvent::getStatus, status)
                .orderByAsc(OutboxEvent::getId)
                .last("LIMIT 20"));
    }

    /** 后台列表：最近 50 条，倒序。 */
    default List<OutboxEvent> findTop50ByOrderByIdDesc() {
        return selectList(Wrappers.<OutboxEvent>lambdaQuery()
                .orderByDesc(OutboxEvent::getId)
                .last("LIMIT 50"));
    }

    /** 按事件号查询，用于人工重投。 */
    default Optional<OutboxEvent> findByEventId(String eventId) {
        return Optional.ofNullable(selectOne(Wrappers.<OutboxEvent>lambdaQuery()
                .eq(OutboxEvent::getEventId, eventId)));
    }

    /** 按业务单号查事件，链路追踪看「这笔单通知出去了没有」。 */
    default List<OutboxEvent> findByRefNoOrderByIdDesc(String refNo) {
        return selectList(Wrappers.<OutboxEvent>lambdaQuery()
                .eq(OutboxEvent::getRefNo, refNo)
                .orderByDesc(OutboxEvent::getId));
    }

    /** 商户侧事件日志：报文里带商户号的最近 30 条。 */
    default List<OutboxEvent> findTop30ByPayloadContainingOrderByIdDesc(String payload) {
        return selectList(Wrappers.<OutboxEvent>lambdaQuery()
                .like(OutboxEvent::getPayload, payload)
                .orderByDesc(OutboxEvent::getId)
                .last("LIMIT 30"));
    }
}
