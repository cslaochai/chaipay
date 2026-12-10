package com.chaipay.payment.repository;

import com.chaipay.payment.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 退款单仓储。
 */
public interface RefundRepository extends JpaRepository<Refund, Long> {

    List<Refund> findByIntentNoOrderByIdAsc(String intentNo);

    List<Refund> findAllByOrderByIdDesc();

    List<Refund> findByMerchantNoOrderByIdDesc(String merchantNo);
}
