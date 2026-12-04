package com.corridor.risk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RiskEventRepository extends JpaRepository<RiskEvent, Long> {

    List<RiskEvent> findTop50ByOrderByIdDesc();

    List<RiskEvent> findByMerchantNoOrderByIdDesc(String merchantNo);
}
