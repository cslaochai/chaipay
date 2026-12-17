package com.chaipay.outbox;

import com.chaipay.common.enums.Enums;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 外盒投递器：按批取未投递事件，交给业务侧的实现真正送出（商户 webhook 带签名与退避重试），
 * 没有实现认领的事件只记日志并按已送达处理，保证「至少投递一次」的语义。
 *
 * <p>三个取舍：
 * 一是整批不开事务，一条慢 HTTP 不能把整批事件攥在一个事务里；
 * 二是取事件时按「重试次数升序」而不是纯主键，避免个别投不出去的事件长期占住队头把队列堵死；
 * 三是成功的整批一条 UPDATE 收掉，重试到上限的置 FAILED 退出队列，不再每轮空转。
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    /** 一批取多少条 */
    private static final int BATCH = 200;

    /** 单次调度最多推几批：够清积压，又不会被慢 HTTP 拖住整个调度线程 */
    private static final int ROUNDS_PER_TICK = 20;

    /** 重试上限：到顶置 FAILED，交给人工重投，不再占着队列 */
    private static final int MAX_RETRY = 20;

    private final OutboxRepository repository;
    private final List<OutboxDispatcher> dispatchers;

    public OutboxRelay(OutboxRepository repository, List<OutboxDispatcher> dispatchers) {
        this.repository = repository;
        this.dispatchers = dispatchers;
    }

    /**
     * 轮询未投递事件并逐批发送，未取满一批说明队列已空，提前收工。
     */
    @Scheduled(fixedDelay = 5000)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void relay() {
        for (int round = 0; round < ROUNDS_PER_TICK; round++) {
            if (drainOnce() < BATCH) {
                return;
            }
        }
    }

    /**
     * 推一批：成功的攒成 id 列表一次更新，失败的累加重试次数。
     *
     * @return 本批处理条数，未满一批说明已取空
     */
    private int drainOnce() {
        List<OutboxEvent> pending = repository.findPendingBatch(BATCH);
        if (pending.isEmpty()) {
            return 0;
        }
        List<Long> sentIds = new ArrayList<>(pending.size());
        for (OutboxEvent event : pending) {
            OutboxDispatcher.Delivery result;
            try {
                result = dispatch(event);
            } catch (Exception e) {
                // 业务实现里的异常不能打断整批，剩下的下一轮继续
                log.warn("outbox dispatch error eventId={} type={}: {}",
                        event.getEventId(), event.getEventType(), e.toString());
                result = OutboxDispatcher.Delivery.RETRY;
            }
            if (result == OutboxDispatcher.Delivery.SENT) {
                sentIds.add(event.getId());
                continue;
            }
            if (result == OutboxDispatcher.Delivery.DEFER) {
                // 退避窗口内，本轮没试过，不计重试次数，下一轮再说
                continue;
            }
            event.setRetryCount(event.getRetryCount() + 1);
            if (event.getRetryCount() >= MAX_RETRY) {
                event.setStatus(Enums.OutboxStatus.FAILED);
                log.warn("outbox 重试到上限，置 FAILED 事件 eventId={} type={} retry={}",
                        event.getEventId(), event.getEventType(), event.getRetryCount());
            }
            repository.save(event);
        }
        repository.markSent(sentIds, LocalDateTime.now());
        if (!sentIds.isEmpty()) {
            log.info("outbox 本轮投出 {} 条，失败 {} 条", sentIds.size(), pending.size() - sentIds.size());
        }
        return pending.size();
    }

    /**
     * 找一个认领该类型的实现，没有则只打日志视为已投递（本地演示场景不积压事件）。
     */
    private OutboxDispatcher.Delivery dispatch(OutboxEvent event) {
        OutboxDispatcher handler = dispatchers.stream()
                .filter(d -> d.handles(event.getEventType()))
                .findFirst()
                .orElse(null);
        if (handler != null) {
            return handler.dispatch(event);
        }
        log.info("outbox dispatch eventId={} type={} ref={} (无投递实现，按已送达处理)",
                event.getEventId(), event.getEventType(), event.getRefNo());
        return OutboxDispatcher.Delivery.SENT;
    }
}
