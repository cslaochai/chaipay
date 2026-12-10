package com.chaipay.payment.repository;

import com.chaipay.payment.entity.RiskEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 风控事件仓储。
 */
public interface RiskEventRepository extends JpaRepository<RiskEvent, Long> {

    List<RiskEvent> findTop50ByOrderByIdDesc();

    List<RiskEvent> findAllByOrderByIdDesc();

    List<RiskEvent> findByMerchantNoOrderByIdDesc(String merchantNo);
}
