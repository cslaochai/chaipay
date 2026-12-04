package com.corridor.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentIntentRepository extends JpaRepository<PaymentIntent, Long> {

    Optional<PaymentIntent> findByIntentNo(String intentNo);

    List<PaymentIntent> findAllByOrderByIdDesc();

    List<PaymentIntent> findByMerchantNoOrderByIdDesc(String merchantNo);

    List<PaymentIntent> findByStatusOrderByIdDesc(com.corridor.common.Enums.PaymentStatus status);

    long countByStatus(com.corridor.common.Enums.PaymentStatus status);

    @Query("select coalesce(sum(p.settleAmountMinor), 0) from PaymentIntent p where p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') and p.capturedAt >= ?1")
    long sumCapturedSince(LocalDateTime since);

    @Query("select coalesce(sum(p.platformFeeMinor), 0) from PaymentIntent p where p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') and p.capturedAt >= ?1")
    long sumPlatformFeeSince(LocalDateTime since);

    @Query("select p from PaymentIntent p where p.status in ('CREATED','AUTHORIZING','AUTHORIZED') and p.createdAt <= ?1")
    List<PaymentIntent> findStalePending(LocalDateTime before);

    @Query("select p.channelCode, count(p), coalesce(avg(p.settleAmountMinor), 0) from PaymentIntent p where p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') group by p.channelCode")
    List<Object[]> channelStats();
}
