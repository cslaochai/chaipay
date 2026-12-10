package com.chaipay.payment.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.payment.entity.PaymentIntent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 支付意图仓储：列表、统计与「卡住超过 N 分钟」的巡检查询都在这里。
 */
public interface PaymentIntentRepository extends JpaRepository<PaymentIntent, Long> {

    Optional<PaymentIntent> findByIntentNo(String intentNo);

    List<PaymentIntent> findAllByOrderByIdDesc();

    List<PaymentIntent> findByMerchantNoOrderByIdDesc(String merchantNo);

    List<PaymentIntent> findByStatusOrderByIdDesc(com.chaipay.common.enums.Enums.PaymentStatus status);

    long countByStatus(com.chaipay.common.enums.Enums.PaymentStatus status);

    /** 统计时间窗口内的结算金额合计（已请款口径）。 */
    @Query("select coalesce(sum(p.settleAmountMinor), 0) from PaymentIntent p where p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') and p.capturedAt >= ?1")
    long sumCapturedSince(LocalDateTime since);

    /** 统计时间窗口内的平台手续费合计。 */
    @Query("select coalesce(sum(p.platformFeeMinor), 0) from PaymentIntent p where p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') and p.capturedAt >= ?1")
    long sumPlatformFeeSince(LocalDateTime since);

    /** 巡检：找出创建时间早于阈值仍未完结的单，喂给异常池。 */
    @Query("select p from PaymentIntent p where p.status in ('CREATED','AUTHORIZING','AUTHORIZED') and p.createdAt <= ?1")
    List<PaymentIntent> findStalePending(LocalDateTime before);

    /** 按通道汇总成功笔数与平均金额，用于成功率与成本分析。 */
    @Query("select p.channelCode, count(p), coalesce(avg(p.settleAmountMinor), 0) from PaymentIntent p where p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') group by p.channelCode")
    List<Object[]> channelStats();
}
