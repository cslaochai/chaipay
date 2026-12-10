package com.chaipay.idem;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByMerchantNoAndIdemKey(String merchantNo, String idemKey);

    List<IdempotencyRecord> findAllByOrderByIdDesc();

    List<IdempotencyRecord> findByMerchantNoOrderByIdDesc(String merchantNo);
}
