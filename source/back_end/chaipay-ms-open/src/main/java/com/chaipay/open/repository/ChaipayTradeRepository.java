package com.chaipay.open.repository;

import com.chaipay.open.entity.ChaipayTrade;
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
     * 国内流向图的 KPI：当日付成功的本币交易笔数与金额。
     * 高频造数后当天可能上万笔，聚合交给数据库，不把行拉进内存。
     */
    @Query("select count(t), coalesce(sum(t.amountMinor), 0) from ChaipayTrade t "
            + "where t.status in ('TRADE_SUCCESS','TRADE_FINISHED') and t.currency = 'CNY' "
            + "and t.paidAt >= :from and t.paidAt < :to")
    List<Object[]> paidSummaryBetween(LocalDateTime from, LocalDateTime to);

    /** 国内流向图逐笔飞线：最近的付成功交易，按付款时间倒序。 */
    @Query("select t from ChaipayTrade t where t.status in ('TRADE_SUCCESS','TRADE_FINISHED') and t.currency = 'CNY' "
            + "and t.paidAt >= :from and t.paidAt < :to order by t.paidAt desc")
    List<ChaipayTrade> recentPaidBetween(LocalDateTime from, LocalDateTime to, Pageable page);
}