package com.chaipay.open.repository;

import com.chaipay.open.entity.ChaipayTrade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
/**
 * 网关交易仓储：按平台交易号 / 商户订单号 / 状态查询，供收银台与对账使用。
 */

public interface ChaipayTradeRepository extends JpaRepository<ChaipayTrade, Long> {

    Optional<ChaipayTrade> findByOutTradeNo(String outTradeNo);

    Optional<ChaipayTrade> findByTradeNo(String tradeNo);

    List<ChaipayTrade> findAllByOrderByIdDesc();

    List<ChaipayTrade> findByPaidAtBetween(LocalDateTime from, LocalDateTime to);
}
