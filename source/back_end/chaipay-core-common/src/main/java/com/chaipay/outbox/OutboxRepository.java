package com.chaipay.outbox;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 外盒事件仓储：轮询投递与后台补偿都从这里取数。
 */
public interface OutboxRepository extends BaseRepository<OutboxEvent> {

    /**
     * 取一批待投递事件。
     *
     * <p>排序不是单纯按主键：重试次数少的优先，失败事件被推到队尾，
     * 否则一两条投不出去的事件会一直占住「队头 20 条」的额度，把后面整条队列堵死。
     */
    default List<OutboxEvent> findPendingBatch(int limit) {
        return selectList(Wrappers.<OutboxEvent>lambdaQuery()
                .eq(OutboxEvent::getStatus, Enums.OutboxStatus.PENDING)
                .orderByAsc(OutboxEvent::getRetryCount)
                .orderByAsc(OutboxEvent::getId)
                .last("LIMIT " + limit));
    }

    /** 批量置已送达：整批一条 UPDATE，避免逐条回写把投递吞吐拖到每秒个位数。 */
    default void markSent(List<Long> ids, LocalDateTime sentAt) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        update(null, Wrappers.<OutboxEvent>lambdaUpdate()
                .in(OutboxEvent::getId, ids)
                .set(OutboxEvent::getStatus, Enums.OutboxStatus.SENT)
                .set(OutboxEvent::getSentAt, sentAt));
    }

    /** 后台列表：最近 50 条，倒序。 */
    default List<OutboxEvent> findTop50ByOrderByIdDesc() {
        return selectList(Wrappers.<OutboxEvent>lambdaQuery()
                .orderByDesc(OutboxEvent::getId)
                .last("LIMIT 50"));
    }

    /**
     * 后台列表分页：事件表随交易一直增长，不能固定只取 50 条。
     *
     * @param status 事件状态，可空
     * @param page   分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<OutboxEvent> page(
            Enums.OutboxStatus status,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<OutboxEvent> page) {
        return selectPage(page, Wrappers.<OutboxEvent>lambdaQuery()
                .eq(status != null, OutboxEvent::getStatus, status)
                .orderByDesc(OutboxEvent::getId));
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
