package com.corridor.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, Long> {

    List<PaymentAttempt> findByIntentNoOrderByIdAsc(String intentNo);

    Optional<PaymentAttempt> findByAttemptNo(String attemptNo);

    List<PaymentAttempt> findAllByOrderByIdDesc();

    List<PaymentAttempt> findByStatusOrderByIdAsc(com.corridor.common.Enums.AttemptStatus status);

    long countByStatus(com.corridor.common.Enums.AttemptStatus status);

    List<PaymentAttempt> findBySettledFalseAndStatusOrderByIdAsc(com.corridor.common.Enums.AttemptStatus status);

    List<PaymentAttempt> findByCreatedAtBetweenOrderByIdAsc(java.time.LocalDateTime from, java.time.LocalDateTime to);

    long countByStatusAndSettledFalse(com.corridor.common.Enums.AttemptStatus status);
}
