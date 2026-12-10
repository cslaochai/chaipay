package com.chaipay.settlement.repository;

import com.chaipay.settlement.entity.SettlementPayout;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
/**
 * 打款单仓储：按打款单号查单，分页列出并统计在途金额。
 */

public interface SettlementPayoutRepository extends JpaRepository<SettlementPayout, Long> {

    Optional<SettlementPayout> findByPayoutNo(String payoutNo);

    List<SettlementPayout> findAllByOrderByIdDesc();

    List<SettlementPayout> findByStatusOrderByIdAsc(String status);
}
