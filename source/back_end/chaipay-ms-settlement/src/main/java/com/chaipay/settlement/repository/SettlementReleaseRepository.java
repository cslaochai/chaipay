package com.chaipay.settlement.repository;

import com.chaipay.settlement.entity.SettlementRelease;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 暂扣释放流水仓储。
 */
public interface SettlementReleaseRepository extends JpaRepository<SettlementRelease, Long> {

    List<SettlementRelease> findAllByOrderByIdDesc();

    List<SettlementRelease> findByHoldNoOrderByIdDesc(String holdNo);
}
