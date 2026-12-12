package com.chaipay.outbox;

import com.chaipay.common.enums.Enums;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 外盒投递器：按 id 升序取未投递事件，交给业务侧的实现真正送出（商户 webhook 带签名与退避重试），
 * 没有实现认领的事件只记日志并按已送达处理，保证「至少投递一次」的语义。
 *
 * <p>整批不开事务：一条慢 HTTP 不能把整批事件攥在一个事务里，
 * 否则后面失败重试会把已成功的记录一起回滚。
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository repository;
    private final ObjectProvider<OutboxDispatcher> dispatchers;

    public OutboxRelay(OutboxRepository repository, ObjectProvider<OutboxDispatcher> dispatchers) {
        this.repository = repository;
        this.dispatchers = dispatchers;
    }

    /**
     * 轮询未投递事件并逐条发送，失败留待下一轮重试。
     */
    @Scheduled(fixedDelay = 5000)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void relay() {
        List<OutboxEvent> pending = repository.findTop20ByStatusOrderByIdAsc(Enums.OutboxStatus.PENDING);
        for (OutboxEvent event : pending) {
            boolean ok;
            try {
                ok = dispatch(event);
            } catch (Exception e) {
                // 业务实现里的异常不能打断整批，剩下的下一轮继续
                log.warn("outbox dispatch error eventId={} type={}: {}",
                        event.getEventId(), event.getEventType(), e.toString());
                ok = false;
            }
            if (ok) {
                event.setStatus(Enums.OutboxStatus.SENT);
                event.setSentAt(LocalDateTime.now());
            } else {
                event.setRetryCount(event.getRetryCount() + 1);
                log.warn("outbox dispatch failed eventId={} retry={}", event.getEventId(), event.getRetryCount());
            }
            repository.save(event);
        }
    }

    /**
     * 找一个认领该类型的实现，没有则只打日志视为已投递（本地演示场景不积压事件）。
     */
    private boolean dispatch(OutboxEvent event) {
        for (OutboxDispatcher dispatcher : dispatchers) {
            if (dispatcher.handles(event.getEventType())) {
                return dispatcher.dispatch(event);
            }
        }
        log.info("outbox dispatch eventId={} type={} ref={} (无投递实现，按已送达处理)",
                event.getEventId(), event.getEventType(), event.getRefNo());
        return true;
    }
}