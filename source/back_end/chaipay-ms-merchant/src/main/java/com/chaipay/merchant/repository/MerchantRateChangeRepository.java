package com.chaipay.merchant.repository;

import com.chaipay.merchant.entity.MerchantRateChange;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 费率变更申请仓储。
 */
public interface MerchantRateChangeRepository extends JpaRepository<MerchantRateChange, Long> {

    /** 按变更单号查询。 */
    Optional<MerchantRateChange> findByChangeNo(String changeNo);

    /** 某商户最近一条指定状态的申请，用来阻止重复提交。 */
    Optional<MerchantRateChange> findFirstByMerchantNoAndStatusOrderByIdDesc(String merchantNo, com.chaipay.common.enums.Enums.RateChangeStatus status);

    /** 待审核列表，新申请排前面。 */
    Page<MerchantRateChange> findByStatusOrderByIdDesc(com.chaipay.common.enums.Enums.RateChangeStatus status, Pageable pageable);

    /** 某商户的变更历史。 */
    Page<MerchantRateChange> findByMerchantNoOrderByIdDesc(String merchantNo, Pageable pageable);

    /** 全量变更历史。 */
    Page<MerchantRateChange> findAllByOrderByIdDesc(Pageable pageable);

    /** 待审核数量，用于页面角标。 */
    long countByStatus(com.chaipay.common.enums.Enums.RateChangeStatus status);
}