package com.chaipay.payment.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.payment.entity.PaymentIntent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 支付意图仓储：列表、统计与「卡住超过 N 分钟」的巡检查询都在这里。
 */
public interface PaymentIntentRepository extends JpaRepository<PaymentIntent, Long> {

    Optional<PaymentIntent> findByIntentNo(String intentNo);

    List<PaymentIntent> findAllByOrderByIdDesc();

    List<PaymentIntent> findByMerchantNoOrderByIdDesc(String merchantNo);

    /** 商户控制台：按创建时间窗口取本商户的单，含失败与未完结，用于列表与成功率。 */
    @Query("select p from PaymentIntent p where p.merchantNo = ?1 and p.createdAt >= ?2 order by p.id desc")
    List<PaymentIntent> findByMerchantNoCreatedSince(String merchantNo, LocalDateTime since);

    /** 商户控制台：按请款时间窗口取本商户的成功单，用于交易额与趋势。 */
    @Query("select p from PaymentIntent p where p.merchantNo = ?1 and p.capturedAt >= ?2 order by p.capturedAt desc")
    List<PaymentIntent> findByMerchantNoCapturedSince(String merchantNo, LocalDateTime since);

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

    // ---------------------------------------------------------------- 地图流向

    /**
     * 跨境图按国家聚合：只扫当日窗口，不全表加载。
     * 高频造数下当天可能几万笔，地图每秒轮询两次，必须让数据库做聚合而不是把行拉进内存。
     */
    @Query("select p.country, count(p), coalesce(sum(p.settleAmountMinor), 0), max(p.capturedAt) from PaymentIntent p "
            + "where p.status in :statuses and p.capturedAt >= :since "
            + "and (p.country is null or p.country <> 'CN') and (p.currency is null or p.currency <> 'CNY') "
            + "group by p.country")
    List<Object[]> aggregateCrossByCountry(LocalDateTime since, Collection<Enums.PaymentStatus> statuses);

    /** 跨境图 KPI：当日在用的结算币种。 */
    @Query("select distinct p.currency from PaymentIntent p where p.status in :statuses and p.capturedAt >= :since "
            + "and (p.country is null or p.country <> 'CN') and (p.currency is null or p.currency <> 'CNY')")
    List<String> crossCurrenciesSince(LocalDateTime since, Collection<Enums.PaymentStatus> statuses);

    /** 跨境图逐笔飞线：按请款时间倒序取最近一段，分页参数负责截断。 */
    @Query("select p from PaymentIntent p where p.status in :statuses and p.capturedAt >= :since "
            + "and (p.country is null or p.country <> 'CN') and (p.currency is null or p.currency <> 'CNY') "
            + "order by p.capturedAt desc")
    List<PaymentIntent> recentCross(LocalDateTime since, Collection<Enums.PaymentStatus> statuses, Pageable page);

    /**
     * 国内图 KPI：当日本币单的笔数与金额。
     *
     * <p>不按通道过滤。平台自有钱包 CH_CHAIPAY 的付款同样落在 payment_intent 上，
     * 它的网关交易只是同一笔钱在网关侧的视图（out_trade_no = intent_no）；
     * 早先为了躲开重复计数把 CH_CHAIPAY 剔掉、改用网关交易补，结果造数一切到钱包通道，
     * 国内图就只剩停更的历史单。现在统一以支付单为事实，网关侧只补「没有支付单」的 HIS 扫码。
     */
    @Query("select count(p), coalesce(sum(p.amountMinor), 0) from PaymentIntent p "
            + "where p.status in :statuses and p.capturedAt >= :since "
            + "and (p.country = 'CN' or p.currency = 'CNY')")
    List<Object[]> domesticSummary(LocalDateTime since, Collection<Enums.PaymentStatus> statuses);

    /** 国内图逐笔飞线：城市归属靠单号散列，SQL 分不了组，只取最近一段在内存里散列。 */
    @Query("select p from PaymentIntent p where p.status in :statuses and p.capturedAt >= :since "
            + "and (p.country = 'CN' or p.currency = 'CNY') "
            + "order by p.capturedAt desc")
    List<PaymentIntent> recentDomestic(LocalDateTime since, Collection<Enums.PaymentStatus> statuses, Pageable page);
}
