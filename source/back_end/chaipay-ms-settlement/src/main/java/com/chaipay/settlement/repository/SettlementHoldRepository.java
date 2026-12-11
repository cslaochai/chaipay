package com.chaipay.settlement.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.settlement.entity.SettlementHold;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 结算暂扣仓储。
 */
public interface SettlementHoldRepository extends JpaRepository<SettlementHold, Long> {

    Optional<SettlementHold> findByHoldNo(String holdNo);

    List<SettlementHold> findAllByOrderByIdDesc();

    List<SettlementHold> findByMerchantNoOrderByIdDesc(String merchantNo);

    List<SettlementHold> findByStatusOrderByIdDesc(Enums.HoldStatus status);

    List<SettlementHold> findByMerchantNoAndStatusOrderByIdDesc(String merchantNo, Enums.HoldStatus status);

    /** 同一批次只计提一次：计提原因里带批次号，重跑不会重复扣 */
    boolean existsByReasonContaining(String batchNo);
}
