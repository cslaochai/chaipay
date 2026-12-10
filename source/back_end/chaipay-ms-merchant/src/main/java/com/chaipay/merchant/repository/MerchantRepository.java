package com.chaipay.merchant.repository;

import com.chaipay.merchant.entity.Merchant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 商户仓储。
 */
public interface MerchantRepository extends JpaRepository<Merchant, Long> {

    /** 按商户号查询。 */
    Optional<Merchant> findByMerchantNo(String merchantNo);

    /** 后台列表：新进件排前面。 */
    List<Merchant> findAllByOrderByIdDesc();
}