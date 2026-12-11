package com.chaipay.outbox;

import com.chaipay.common.enums.Enums;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 外盒投递器：真实环境这里换成发 Kafka / 商户 webhook（带签名与重试）。
 * 本项目只在本地标记 SENT 并打印，保证「至少投递一次」的语义可演示。
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository repository;

    public OutboxRelay(OutboxRepository repository) {
        this.repository = repository;
    }

    /**
     * 轮询未投递事件并逐条发送，失败留待下一轮重试。
     */
    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void relay() {
        List<OutboxEvent> pending = repository.findTop20ByStatusOrderByIdAsc(Enums.OutboxStatus.PENDING);
        for (OutboxEvent event : pending) {
            try {
                // 模拟投递：真实实现为 HTTP 调用 + 签名 + 退避重试
                log.info("outbox dispatch eventId={} type={} ref={}", event.getEventId(), event.getEventType(), event.getRefNo());
                event.setStatus(Enums.OutboxStatus.SENT);
                event.setSentAt(LocalDateTime.now());
            } catch (Exception e) {
                event.setRetryCount(event.getRetryCount() + 1);
                log.warn("outbox dispatch failed eventId={} retry={}", event.getEventId(), event.getRetryCount());
            }
            repository.save(event);
        }
    }
}
