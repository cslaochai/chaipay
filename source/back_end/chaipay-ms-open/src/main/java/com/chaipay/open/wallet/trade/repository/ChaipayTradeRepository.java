package com.chaipay.open.wallet.trade.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.open.wallet.trade.entity.ChaipayTrade;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 网关交易仓储：按平台交易号 / 商户订单号 / 状态查询，供收银台与对账使用。
 */
public interface ChaipayTradeRepository extends BaseRepository<ChaipayTrade> {

    /** 按商户订单号查询。 */
    default Optional<ChaipayTrade> findByOutTradeNo(String outTradeNo) {
        return Optional.ofNullable(selectOne(Wrappers.<ChaipayTrade>lambdaQuery()
                .eq(ChaipayTrade::getOutTradeNo, outTradeNo)));
    }

    /** 按平台交易号查询。 */
    default Optional<ChaipayTrade> findByTradeNo(String tradeNo) {
        return Optional.ofNullable(selectOne(Wrappers.<ChaipayTrade>lambdaQuery()
                .eq(ChaipayTrade::getTradeNo, tradeNo)));
    }

    /** 后台列表：新交易在前。 */
    default List<ChaipayTrade> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<ChaipayTrade>lambdaQuery().orderByDesc(ChaipayTrade::getId));
    }

    /** 后台列表：只取最近 N 笔，LIMIT 下推，一万七千笔不会全查出来再截断。 */
    default List<ChaipayTrade> findRecent(int limit) {
        return selectList(Wrappers.<ChaipayTrade>lambdaQuery()
                .orderByDesc(ChaipayTrade::getId)
                .last("LIMIT " + limit));
    }

    /** 时间窗口内的交易，对账用。 */
    default List<ChaipayTrade> findByPaidAtBetween(LocalDateTime from, LocalDateTime to) {
        return selectList(Wrappers.<ChaipayTrade>lambdaQuery()
                .ge(ChaipayTrade::getPaidAt, from)
                .lt(ChaipayTrade::getPaidAt, to));
    }

    /**
     * 国内流向图的 HIS 侧 KPI：当日在本币下「没有对应支付单」的付成功交易笔数与金额。
     *
     * <p>网关交易和支付单是一一对应的：收银台、商户收单走 payment_intent 预下单，
     * 网关落的 chaipay_trade 用 out_trade_no 回指 intent_no。只有 HIS 收费台直连网关下的单
     * 才没有这张支付单。不按这个口径筛，同一笔钱会被「商户收单」和「院内扫码」各算一遍。
     *
     * <p>高频造数后当天可能上万笔，聚合交给数据库，不把行拉进内存。
     *
     * <p>返回单行 Map（列名为别名）：MyBatis 不支持把一行映射成 Object[]，
     * 聚合一律按别名取列。
     */
    @Select("SELECT COUNT(*) AS txCount, COALESCE(SUM(t.amount_minor), 0) AS amountMinor FROM chaipay_trade t "
            + "WHERE t.status IN ('TRADE_SUCCESS','TRADE_FINISHED') AND t.currency = #{currency} "
            + "AND t.paid_at >= #{from} AND t.paid_at < #{to} "
            + "AND NOT EXISTS (SELECT 1 FROM payment_intent p WHERE p.intent_no = t.out_trade_no)")
    Map<String, Object> gatewayOnlySummaryBetween(@Param("from") LocalDateTime from,
                                                  @Param("to") LocalDateTime to,
                                                  @Param("currency") String currency);

    /** 国内流向图 HIS 侧逐笔飞线：最近的直连网关交易，按付款时间倒序。 */
    @Select("SELECT t.* FROM chaipay_trade t "
            + "WHERE t.status IN ('TRADE_SUCCESS','TRADE_FINISHED') AND t.currency = #{currency} "
            + "AND t.paid_at >= #{from} AND t.paid_at < #{to} "
            + "AND NOT EXISTS (SELECT 1 FROM payment_intent p WHERE p.intent_no = t.out_trade_no) "
            + "ORDER BY t.paid_at DESC LIMIT #{limit}")
    List<ChaipayTrade> recentGatewayOnlyBetween(@Param("from") LocalDateTime from,
                                                @Param("to") LocalDateTime to,
                                                @Param("currency") String currency,
                                                @Param("limit") int limit);
}
