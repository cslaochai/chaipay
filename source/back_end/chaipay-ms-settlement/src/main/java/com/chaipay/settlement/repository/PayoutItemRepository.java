package com.chaipay.settlement.repository;

import com.chaipay.settlement.entity.PayoutItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
/**
 * 打款明细仓储：按打款单查本次覆盖的结算单，成功时逐条核销。
 */

public interface PayoutItemRepository extends JpaRepository<PayoutItem, Long> {

    List<PayoutItem> findByPayoutNoOrderByIdAsc(String payoutNo);
}
