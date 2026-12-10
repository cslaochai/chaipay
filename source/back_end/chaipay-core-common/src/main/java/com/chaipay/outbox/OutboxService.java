package com.chaipay.outbox;

import com.chaipay.common.util.IdGen;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 外盒写入入口：业务事务内调用 {@link #publish}，事件与业务数据同生共死。
 */
@Service
public class OutboxService {

    private final OutboxRepository repository;

    public OutboxService(OutboxRepository repository) {
        this.repository = repository;
    }

    /**
     * 发布一条待投递事件。必须在业务事务内调用，才能保证「状态改了事件一定在」。
     *
     * @param eventType 事件类型，如 PAYMENT_CAPTURED、REFUND_SUCCEEDED
     * @param refNo     关联业务单号，便于按单追踪
     * @param payload   事件体，JSON 字符串
     */
    @Transactional
    public void publish(String eventType, String refNo, String payload) {
        OutboxEvent event = new OutboxEvent();
        event.setEventId(IdGen.next("EVT"));
        event.setEventType(eventType);
        event.setRefNo(refNo);
        event.setPayload(payload);
        repository.save(event);
    }

    /** 后台列表：最近 50 条事件，倒序。 */
    public java.util.List<OutboxEvent> recent() {
        return repository.findTop50ByOrderByIdDesc();
    }
}