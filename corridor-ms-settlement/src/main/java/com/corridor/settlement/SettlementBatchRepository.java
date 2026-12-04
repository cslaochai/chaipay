package com.corridor.settlement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SettlementBatchRepository extends JpaRepository<SettlementBatch, Long> {

    Optional<SettlementBatch> findByBatchNo(String batchNo);

    List<SettlementBatch> findAllByOrderByIdDesc();

    List<SettlementBatch> findBySettleDateOrderByIdDesc(LocalDate settleDate);
}
