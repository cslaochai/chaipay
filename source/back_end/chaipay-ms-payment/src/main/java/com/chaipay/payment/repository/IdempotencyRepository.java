package com.chaipay.payment.repository;

import com.chaipay.payment.entity.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 幂等记录仓储：(merchant_no, idem_key) 唯一，查询基本都按这两个字段。
 */
public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByMerchantNoAndIdemKey(String merchantNo, String idemKey);

    List<IdempotencyRecord> findAllByOrderByIdDesc();

    List<IdempotencyRecord> findByMerchantNoOrderByIdDesc(String merchantNo);
}
