package com.chaipay.outbox;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findTop20ByStatusOrderByIdAsc(String status);

    List<OutboxEvent> findTop50ByOrderByIdDesc();

    Optional<OutboxEvent> findByEventId(String eventId);
}
