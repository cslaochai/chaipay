package com.chaipay.settlement.repository;

import com.chaipay.settlement.entity.SettlementBatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
/**
 * 清算批次仓储：按结算日与渠道查批次，倒序列出。
 */

public interface SettlementBatchRepository extends JpaRepository<SettlementBatch, Long> {

    Optional<SettlementBatch> findByBatchNo(String batchNo);

    List<SettlementBatch> findAllByOrderByIdDesc();

    List<SettlementBatch> findBySettleDateOrderByIdDesc(LocalDate settleDate);
}
