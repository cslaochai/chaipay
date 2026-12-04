package com.corridor.chaipay.repository;

import com.corridor.chaipay.entity.ChaipayTrade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ChaipayTradeRepository extends JpaRepository<ChaipayTrade, Long> {

    Optional<ChaipayTrade> findByOutTradeNo(String outTradeNo);

    Optional<ChaipayTrade> findByTradeNo(String tradeNo);

    List<ChaipayTrade> findAllByOrderByIdDesc();

    List<ChaipayTrade> findByPaidAtBetween(LocalDateTime from, LocalDateTime to);
}
