package com.chaipay.refund.repository;

import com.chaipay.refund.vo.RefundLedgerRow;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 退款台账：把核心 {@code refund}（平台代客、钱包产品）与开放平台 {@code chaipay_refund}（商户自己发起）
 * 两张单子按统一口径叠成一张视图。
 *
 * <p>为什么要叠：退款的主路径是商户经开放平台 {@code /trade/refund} 自己退，
 * 平台代客退款只是客服兜底。只列一张表，运营在台账里根本看不到「商户自己退了多少」，
 * 这页也就成了半张账。
 *
 * <p>两张表的差异在口径上抹平：状态统一成 SUCCEEDED / CREATED / FAILED，
 * 商户号对开放平台退款靠 {@code chaipay_trade} 补（退款表本身不带商户号），
 * 手续费、结算金额、客服工单、操作人只有平台代客退款有，商户自主退款给 0 或空。
 *
 * <p>时间条件写在各分支里，各自走各自的 created_at 索引，不把两张表都扫完再过滤。
 *
 * <p>注解里的 SQL 先过 MyBatis 的 XML 解析器：字符 {@code <} 必须写成 {@code &lt;}，
 * 写成原字符会在启动时抛 SAXParseException，编译期拦不住。
 */
public interface RefundLedgerRepository {

    /** 两张退款单的并集，字段顺序与 {@link RefundLedgerRow} 对齐。 */
    String UNION_SQL = """
            SELECT r.refund_no AS refundNo, 'PLATFORM' AS source, r.intent_no AS intentNo,
                   r.merchant_no AS merchantNo, r.amount_minor AS amountMinor, r.currency AS currency,
                   r.settle_amount_minor AS settleAmountMinor, r.fee_minor AS feeMinor,
                   r.ticket_no AS ticketNo, r.operator AS operator,
                   CASE r.status WHEN 'SUCCEEDED' THEN 'SUCCEEDED' WHEN 'CREATED' THEN 'CREATED' ELSE 'FAILED' END AS status,
                   r.reason AS reason, r.created_at AS createdAt
            FROM refund r
            WHERE r.created_at &gt;= #{from} AND r.created_at &lt; #{to}
            UNION ALL
            SELECT c.refund_no, 'MERCHANT', c.out_trade_no, t.merchant_no, c.amount_minor, c.currency,
                   0, 0, NULL, NULL,
                   CASE c.status WHEN 'REFUND_SUCCESS' THEN 'SUCCEEDED' ELSE 'FAILED' END,
                   c.reason, c.created_at
            FROM chaipay_refund c
            LEFT JOIN chaipay_trade t ON t.trade_no = c.trade_no
            WHERE c.created_at &gt;= #{from} AND c.created_at &lt; #{to}
            """;

    /** 并集上的过滤条件，列表与计数共用。 */
    String FILTER_SQL = """
            <where>
              <if test="merchantNo != null and merchantNo != ''">AND x.merchantNo = #{merchantNo}</if>
              <if test="refundNo != null and refundNo != ''">AND x.refundNo = #{refundNo}</if>
              <if test="intentNo != null and intentNo != ''">AND x.intentNo = #{intentNo}</if>
              <if test="status != null and status != ''">AND x.status = #{status}</if>
              <if test="source != null and source != ''">AND x.source = #{source}</if>
            </where>
            """;

    /**
     * 台账分页：时间倒序，同秒按退款单号倒序，保证翻页稳定。
     *
     * @param from       发起时间下界（含）
     * @param to         发起时间上界（不含）
     * @param merchantNo 商户号，可空
     * @param refundNo   退款单号，可空
     * @param intentNo   原交易号，可空
     * @param status     归一化状态，可空
     * @param source     来源，可空
     * @param offset     起始行
     * @param size       每页条数
     * @return 台账行
     */
    @Select("<script>SELECT x.* FROM (" + UNION_SQL + ") x " + FILTER_SQL
            + " ORDER BY x.createdAt DESC, x.refundNo DESC LIMIT #{offset}, #{size}</script>")
    List<RefundLedgerRow> findPage(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                   @Param("merchantNo") String merchantNo, @Param("refundNo") String refundNo,
                                   @Param("intentNo") String intentNo, @Param("status") String status,
                                   @Param("source") String source,
                                   @Param("offset") long offset, @Param("size") int size);

    /** 台账总数，条件与 {@link #findPage} 一致。 */
    @Select("<script>SELECT COUNT(*) FROM (" + UNION_SQL + ") x " + FILTER_SQL + "</script>")
    long count(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
               @Param("merchantNo") String merchantNo, @Param("refundNo") String refundNo,
               @Param("intentNo") String intentNo, @Param("status") String status,
               @Param("source") String source);

    /**
     * 台账页头汇总：笔数、成功、待审批、失败。
     *
     * <p>不汇总金额——两个来源可能混着币种，跨币种加出来的数没法用，金额按单看。
     */
    @Select("<script>SELECT COUNT(*) AS total, "
            + "COALESCE(SUM(x.status = 'SUCCEEDED'), 0) AS succeeded, "
            + "COALESCE(SUM(x.status = 'CREATED'), 0) AS pending, "
            + "COALESCE(SUM(x.status = 'FAILED'), 0) AS failed "
            + "FROM (" + UNION_SQL + ") x " + FILTER_SQL + "</script>")
    Map<String, Object> summary(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                @Param("merchantNo") String merchantNo, @Param("refundNo") String refundNo,
                                @Param("intentNo") String intentNo, @Param("status") String status,
                                @Param("source") String source);
}
