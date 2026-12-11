package com.chaipay.dispute.repository;

import com.chaipay.dispute.entity.Dispute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 拒付案件仓储。
 */
public interface DisputeRepository extends JpaRepository<Dispute, Long> {

    /** 按案件号查询。 */
    Optional<Dispute> findByDisputeNo(String disputeNo);

    /** 查某笔支付下的全部拒付记录，用于「一笔交易只能开一个案件」的校验。 */
    List<Dispute> findByIntentNoOrderByIdAsc(String intentNo);

    /** 后台列表：新案件排前面。 */
    List<Dispute> findAllByOrderByIdDesc();

    /** 商户端列表：只看自己的案件。 */
    List<Dispute> findByMerchantNoOrderByIdDesc(String merchantNo);
}
