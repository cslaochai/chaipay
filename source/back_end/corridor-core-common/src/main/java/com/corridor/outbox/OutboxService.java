package com.corridor.outbox;

import com.corridor.common.IdGen;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxService {

    private final OutboxRepository repository;

    public OutboxService(OutboxRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void publish(String eventType, String refNo, String payload) {
        OutboxEvent event = new OutboxEvent();
        event.setEventId(IdGen.next("EVT"));
        event.setEventType(eventType);
        event.setRefNo(refNo);
        event.setPayload(payload);
        repository.save(event);
    }

    public java.util.List<OutboxEvent> recent() {
        return repository.findTop50ByOrderByIdDesc();
    }
}
