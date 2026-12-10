package com.chaipay.settlement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SettlementPayoutRepository extends JpaRepository<SettlementPayout, Long> {

    Optional<SettlementPayout> findByPayoutNo(String payoutNo);

    List<SettlementPayout> findAllByOrderByIdDesc();

    List<SettlementPayout> findByStatusOrderByIdAsc(String status);
}
