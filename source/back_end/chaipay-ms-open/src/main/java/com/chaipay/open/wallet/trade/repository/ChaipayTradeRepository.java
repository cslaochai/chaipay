package com.chaipay.open.wallet.trade.repository;

import com.chaipay.open.wallet.trade.entity.ChaipayTrade;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
/**
 * 网关交易仓储：按平台交易号 / 商户订单号 / 状态查询，供收银台与对账使用。
 */

public interface ChaipayTradeRepository extends JpaRepository<ChaipayTrade, Long> {

    Optional<ChaipayTrade> findByOutTradeNo(String outTradeNo);

    Optional<ChaipayTrade> findByTradeNo(String tradeNo);

    List<ChaipayTrade> findAllByOrderByIdDesc();

    List<ChaipayTrade> findByPaidAtBetween(LocalDateTime from, LocalDateTime to);

    /**
     * 国内流向图的 HIS 侧 KPI：当日在本币下「没有对应支付单」的付成功交易笔数与金额。
     *
     * <p>网关交易和支付单是一一对应的：收银台、商户收单走 payment_intent 预下单，
     * 网关落的 chaipay_trade 用 out_trade_no 回指 intent_no。只有 HIS 收费台直连网关下的单
     * 才没有这张支付单。不按这个口径筛，同一笔钱会被「商户收单」和「院内扫码」各算一遍。
     *
     * <p>高频造数后当天可能上万笔，聚合交给数据库，不把行拉进内存。
     */
    @Query("select count(t), coalesce(sum(t.amountMinor), 0) from ChaipayTrade t "
            + "where t.status in ('TRADE_SUCCESS','TRADE_FINISHED') and t.currency = :currency "
            + "and t.paidAt >= :from and t.paidAt < :to "
            + "and not exists (select 1 from PaymentIntent p where p.intentNo = t.outTradeNo)")
    List<Object[]> gatewayOnlySummaryBetween(LocalDateTime from, LocalDateTime to, String currency);

    /** 国内流向图 HIS 侧逐笔飞线：最近的直连网关交易，按付款时间倒序。 */
    @Query("select t from ChaipayTrade t where t.status in ('TRADE_SUCCESS','TRADE_FINISHED') and t.currency = :currency "
            + "and t.paidAt >= :from and t.paidAt < :to "
            + "and not exists (select 1 from PaymentIntent p where p.intentNo = t.outTradeNo) "
            + "order by t.paidAt desc")
    List<ChaipayTrade> recentGatewayOnlyBetween(LocalDateTime from, LocalDateTime to, String currency, Pageable page);
}