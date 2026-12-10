package com.chaipay.open.repository;

import com.chaipay.open.entity.ChaipayRefund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ChaipayRefundRepository extends JpaRepository<ChaipayRefund, Long> {

    Optional<ChaipayRefund> findByOutRefundNo(String outRefundNo);

    List<ChaipayRefund> findByCreatedAtBetween(LocalDateTime from, LocalDateTime to);
}