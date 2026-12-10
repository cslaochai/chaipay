package com.chaipay.settlement.repository;

import com.chaipay.settlement.entity.SettlementItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
/**
 * 结算明细仓储：按批次查明细、按商户与币种汇总待结算金额。
 */

public interface SettlementItemRepository extends JpaRepository<SettlementItem, Long> {

    List<SettlementItem> findByBatchNoOrderByIdAsc(String batchNo);
}
