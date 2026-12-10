package com.chaipay.settlement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayoutItemRepository extends JpaRepository<PayoutItem, Long> {

    List<PayoutItem> findByPayoutNoOrderByIdAsc(String payoutNo);
}
