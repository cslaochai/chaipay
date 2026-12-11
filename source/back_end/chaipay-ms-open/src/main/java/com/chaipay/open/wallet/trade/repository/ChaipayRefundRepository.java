package com.chaipay.open.wallet.trade.repository;

import com.chaipay.open.wallet.trade.entity.ChaipayRefund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
/**
 * 网关退款仓储：按交易号查退款记录，累计已退金额以此为准。
 */

public interface ChaipayRefundRepository extends JpaRepository<ChaipayRefund, Long> {

    Optional<ChaipayRefund> findByOutRefundNo(String outRefundNo);

    List<ChaipayRefund> findByCreatedAtBetween(LocalDateTime from, LocalDateTime to);
}
