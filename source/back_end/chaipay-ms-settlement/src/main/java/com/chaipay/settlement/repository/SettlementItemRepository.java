package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.SettlementItem;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 结算明细仓储：按批次查明细、按商户与币种汇总待结算金额。
 */
public interface SettlementItemRepository extends BaseRepository<SettlementItem> {

    /** 某批次下的全部明细。 */
    default List<SettlementItem> findByBatchNoOrderByIdAsc(String batchNo) {
        return selectList(Wrappers.<SettlementItem>lambdaQuery()
                .eq(SettlementItem::getBatchNo, batchNo)
                .orderByAsc(SettlementItem::getId));
    }

    /** 反查：某一笔支付单进了哪个结算批次（链路追踪用，一笔单只会入一次批）。 */
    default Optional<SettlementItem> findByIntentNo(String intentNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SettlementItem>lambdaQuery()
                .eq(SettlementItem::getIntentNo, intentNo)
                .orderByDesc(SettlementItem::getId)
                .last("LIMIT 1")));
    }

    /**
     * 结算单：批次内按商户汇总，一条 SQL 出结果。
     *
     * <p>原来是「遍历批次 → 查明细 → 逐笔反查支付单再在内存里聚合」，
     * 三千多个批次、四万多条明细，一次要查上万次支付单；现在库内分组，只取前 500 行。
     *
     * @return 每行对应 批次 × 商户
     */
    @Select("SELECT b.batch_no AS batchNo, b.settle_date AS settleDate, b.channel_code AS channelCode, "
            + "b.currency AS currency, p.merchant_no AS merchantNo, p.merchant_name AS merchantName, "
            + "COALESCE(SUM(i.gross_minor), 0) AS grossMinor, "
            + "COALESCE(SUM(i.channel_cost_minor), 0) AS costMinor, "
            + "COALESCE(SUM(i.net_minor), 0) AS netMinor, COUNT(*) AS itemCount "
            + "FROM settlement_item i "
            + "JOIN settlement_batch b ON b.batch_no = i.batch_no "
            + "JOIN payment_intent p ON p.intent_no = i.intent_no "
            + "GROUP BY b.batch_no, b.settle_date, b.channel_code, b.currency, p.merchant_no, p.merchant_name "
            + "ORDER BY b.batch_no DESC LIMIT 500")
    List<Map<String, Object>> statementRows();

    /**
     * 结算单分页：同一条分组 SQL，关键字在库内过滤商户号/商户名。
     * 分页由 MyBatis-Plus 插件接管（GROUP BY 场景关掉 count 列优化，走 COUNT(*) 包一层）。
     *
     * @param page    分页参数
     * @param keyword 商户号或商户名，可空
     * @return 每行对应 批次 × 商户
     */
    @Select("""
            <script>
            SELECT b.batch_no AS batchNo, b.settle_date AS settleDate, b.channel_code AS channelCode,
                   b.currency AS currency, p.merchant_no AS merchantNo, p.merchant_name AS merchantName,
                   COALESCE(SUM(i.gross_minor), 0) AS grossMinor,
                   COALESCE(SUM(i.channel_cost_minor), 0) AS costMinor,
                   COALESCE(SUM(i.net_minor), 0) AS netMinor, COUNT(*) AS itemCount
            FROM settlement_item i
            JOIN settlement_batch b ON b.batch_no = i.batch_no
            JOIN payment_intent p ON p.intent_no = i.intent_no
            <where>
                <if test="keyword != null and keyword != ''">
                    AND (p.merchant_no LIKE CONCAT('%', #{keyword}, '%')
                         OR p.merchant_name LIKE CONCAT('%', #{keyword}, '%'))
                </if>
            </where>
            GROUP BY b.batch_no, b.settle_date, b.channel_code, b.currency, p.merchant_no, p.merchant_name
            ORDER BY b.batch_no DESC
            </script>
            """)
    com.baomidou.mybatisplus.core.metadata.IPage<Map<String, Object>> statementRowsPage(
            com.baomidou.mybatisplus.core.metadata.IPage<Map<String, Object>> page,
            @Param("keyword") String keyword);

    /**
     * 出款单明细：该商户该币种、结算日晚于上期期末的可结算交易，一条 SQL 按批次+支付单取回。
     *
     * <p>原来是「遍历全部批次 → 每批查全部明细 → 逐笔反查支付单」，
     * 四千个批次、四万条明细，生成一张出款单要跑四万次支付单查询。
     * 商户、币种、结算日都是库里有索引的条件，没必要搬到内存里比。
     *
     * @param merchantNo 商户号
     * @param currency   结算币种
     * @param afterDate  只取结算日晚于该日的明细，可空
     * @return 每行含 intent_no / gross_minor / channel_cost_minor / settle_date
     */
    @Select("""
            <script>
            SELECT i.intent_no AS intent_no, i.gross_minor AS gross_minor,
                   i.channel_cost_minor AS channel_cost_minor, b.settle_date AS settle_date
            FROM settlement_item i
            JOIN settlement_batch b ON b.batch_no = i.batch_no
            JOIN payment_intent p ON p.intent_no = i.intent_no
            WHERE p.merchant_no = #{merchantNo}
              AND p.settle_currency = #{currency}
            <if test="afterDate != null">AND b.settle_date &gt; #{afterDate}</if>
            ORDER BY b.settle_date ASC, i.id ASC
            </script>
            """)
    List<Map<String, Object>> payoutTrades(@Param("merchantNo") String merchantNo,
                                           @Param("currency") String currency,
                                           @Param("afterDate") java.time.LocalDate afterDate);
}
