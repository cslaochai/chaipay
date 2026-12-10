package com.chaipay.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    List<Refund> findByIntentNoOrderByIdAsc(String intentNo);

    List<Refund> findAllByOrderByIdDesc();

    List<Refund> findByMerchantNoOrderByIdDesc(String merchantNo);
}
