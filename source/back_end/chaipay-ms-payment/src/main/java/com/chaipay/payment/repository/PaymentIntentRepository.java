package com.chaipay.payment.repository;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.payment.entity.PaymentIntent;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 支付意图仓储：列表、统计与「卡住超过 N 分钟」的巡检查询都在这里。
 */
public interface PaymentIntentRepository extends BaseRepository<PaymentIntent> {

    /** 按支付单号查询。 */
    default Optional<PaymentIntent> findByIntentNo(String intentNo) {
        return Optional.ofNullable(selectOne(Wrappers.<PaymentIntent>lambdaQuery()
                .eq(PaymentIntent::getIntentNo, intentNo)));
    }

    /** 后台列表：新单在前。 */
    default List<PaymentIntent> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<PaymentIntent>lambdaQuery().orderByDesc(PaymentIntent::getId));
    }

    /**
     * 后台列表：过滤与截断都下推到数据库。
     *
     * <p>原来是把全表（五万多行）查出来再在内存里筛状态、取前 N 条，
     * 现在 WHERE + ORDER BY + LIMIT 一次完成，翻页也只扫需要的那几行。
     *
     * @param merchantNo 商户号，空则不过滤
     * @param status     状态，null 则不过滤
     * @param limit      最大返回条数，已被调用方收敛到 1..500
     * @return 支付单列表
     */
    default List<PaymentIntent> findRecent(String merchantNo, Enums.PaymentStatus status, int limit) {
        return selectList(Wrappers.<PaymentIntent>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), PaymentIntent::getMerchantNo, merchantNo)
                .eq(status != null, PaymentIntent::getStatus, status)
                .orderByDesc(PaymentIntent::getId)
                .last("LIMIT " + limit));
    }

    /** 异常池：只取未完结的单，库内截断到 500 单，避免全表扫描。 */
    @Select("SELECT * FROM payment_intent WHERE status IN ('AUTHORIZING', 'AUTHORIZED') "
            + "ORDER BY id DESC LIMIT 500")
    List<PaymentIntent> findOpenIntents();

    /**
     * 运营台交易列表：分页、过滤、排序全部下推到数据库。
     *
     * <p>交易已经上百万笔（一天六万多、三十天一百八十万），
     * 既不能「取最近 N 条再在前端翻页」，也不能不带时间窗全表扫。
     * 这里按「创建时间区间 + 主键倒序」出结果，配合 idx_intent_created(created_at, id)，
     * 区间内的行本身就是按时间有序的，倒序扫不需要额外排序。
     *
     * @param merchantNo 商户号，可空
     * @param status     状态，null 不过滤
     * @param from       创建时间下界（含），可空
     * @param to         创建时间上界（不含），可空
     * @param keyword    单号关键字（交易单号或平台单号），可空
     * @param page       分页参数
     * @return 分页结果
     */
    default IPage<PaymentIntent> searchPage(String merchantNo, Enums.PaymentStatus status,
                                           LocalDateTime from, LocalDateTime to,
                                           String keyword, Page<PaymentIntent> page) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        return selectPage(page, Wrappers.<PaymentIntent>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), PaymentIntent::getMerchantNo, merchantNo)
                .eq(status != null, PaymentIntent::getStatus, status)
                .ge(from != null, PaymentIntent::getCreatedAt, from)
                .lt(to != null, PaymentIntent::getCreatedAt, to)
                .and(kw != null, w -> w.like(PaymentIntent::getOrderNo, kw).or().like(PaymentIntent::getIntentNo, kw))
                .orderByDesc(PaymentIntent::getId));
    }

    /** 日对账单：按币种汇总交易笔数、交易额、手续费。 */
    @Select("SELECT currency AS currency, COUNT(*) AS txCount, "
            + "COALESCE(SUM(amount_minor), 0) AS grossMinor, "
            + "COALESCE(SUM(platform_fee_minor), 0) AS feeMinor "
            + "FROM payment_intent WHERE created_at >= #{from} AND created_at < #{to} "
            + "GROUP BY currency ORDER BY grossMinor DESC")
    List<Map<String, Object>> billTotals(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 日对账单：按商户汇总前 N 名。 */
    @Select("SELECT merchant_no AS merchantNo, merchant_name AS merchantName, currency AS currency, "
            + "COUNT(*) AS txCount, COALESCE(SUM(amount_minor), 0) AS grossMinor, "
            + "COALESCE(SUM(platform_fee_minor), 0) AS feeMinor "
            + "FROM payment_intent WHERE created_at >= #{from} AND created_at < #{to} "
            + "GROUP BY merchant_no, merchant_name, currency ORDER BY grossMinor DESC LIMIT #{limit}")
    List<Map<String, Object>> billMerchants(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                            @Param("limit") int limit);

    /** 日对账单：当日最近 N 笔明细。 */
    @Select("SELECT * FROM payment_intent WHERE created_at >= #{from} AND created_at < #{to} "
            + "ORDER BY id DESC LIMIT #{limit}")
    List<PaymentIntent> billDetails(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                    @Param("limit") int limit);

    /**
     * 报表导出：按创建时间窗口取数，时间条件与条数都在库内收敛。
     *
     * @param from  起始时间（含）
     * @param to    结束时间（不含）
     * @param limit 最大行数
     * @return 窗口内支付单，新单在前
     */
    default List<PaymentIntent> findByCreatedAtBetween(LocalDateTime from, LocalDateTime to, int limit) {
        return selectList(Wrappers.<PaymentIntent>lambdaQuery()
                .ge(PaymentIntent::getCreatedAt, from)
                .lt(PaymentIntent::getCreatedAt, to)
                .orderByDesc(PaymentIntent::getId)
                .last("LIMIT " + limit));
    }

    /** 商户端列表：只看自己的单。 */
    default List<PaymentIntent> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<PaymentIntent>lambdaQuery()
                .eq(PaymentIntent::getMerchantNo, merchantNo)
                .orderByDesc(PaymentIntent::getId));
    }

    /** 商户控制台：按创建时间窗口取本商户的单，含失败与未完结，用于列表与成功率。 */
    @Select("SELECT * FROM payment_intent WHERE merchant_no = #{merchantNo} "
            + "AND created_at >= #{since} ORDER BY id DESC")
    List<PaymentIntent> findByMerchantNoCreatedSince(@Param("merchantNo") String merchantNo,
                                                    @Param("since") LocalDateTime since);

    /** 商户控制台：按请款时间窗口取本商户的成功单，用于交易额与趋势。 */
    @Select("SELECT * FROM payment_intent WHERE merchant_no = #{merchantNo} "
            + "AND captured_at >= #{since} ORDER BY captured_at DESC")
    List<PaymentIntent> findByMerchantNoCapturedSince(@Param("merchantNo") String merchantNo,
                                                     @Param("since") LocalDateTime since);

    /** 商户到账播报：窗口内已收款的单，按请款时间倒序取最近 N 笔，库内截断。 */
    @Select("SELECT * FROM payment_intent WHERE merchant_no = #{merchantNo} "
            + "AND status IN ('CAPTURED', 'PARTIALLY_REFUNDED') "
            + "AND captured_at >= #{since} ORDER BY captured_at DESC, id DESC LIMIT #{limit}")
    List<PaymentIntent> findReceiptsSince(@Param("merchantNo") String merchantNo,
                                          @Param("since") LocalDateTime since,
                                          @Param("limit") int limit);

    /** 按状态筛选，新单在前。 */
    default List<PaymentIntent> findByStatusOrderByIdDesc(Enums.PaymentStatus status) {
        return selectList(Wrappers.<PaymentIntent>lambdaQuery()
                .eq(PaymentIntent::getStatus, status)
                .orderByDesc(PaymentIntent::getId));
    }

    /** 某状态的单量。 */
    default long countByStatus(Enums.PaymentStatus status) {
        Long total = selectCount(Wrappers.<PaymentIntent>lambdaQuery().eq(PaymentIntent::getStatus, status));
        return total == null ? 0L : total;
    }

    /** 看板：今日请款单量，库内计数，不把当天单子拉进内存。 */
    @Select("SELECT COUNT(*) FROM payment_intent WHERE status = 'CAPTURED' AND captured_at >= #{since}")
    long countCapturedSince(@Param("since") LocalDateTime since);

    /**
     * 看板：今日按结算币种汇总交易额与笔数。
     *
     * <p>返回列别名固定为 currency / amountMinor / txCount，服务层按别名读，
     * 不依赖列顺序。当天可能上万笔，聚合必须交给数据库。
     */
    @Select("SELECT settle_currency AS currency, COALESCE(SUM(settle_amount_minor), 0) AS amountMinor, "
            + "COUNT(*) AS txCount FROM payment_intent "
            + "WHERE status = 'CAPTURED' AND captured_at >= #{since} GROUP BY settle_currency")
    List<Map<String, Object>> volumesCapturedSince(@Param("since") LocalDateTime since);

    /** 看板：最近 N 笔，库内截断，避免全表加载后取前十条。 */
    @Select("SELECT * FROM payment_intent ORDER BY id DESC LIMIT #{limit}")
    List<PaymentIntent> findRecent(@Param("limit") int limit);

    /** 统计时间窗口内的结算金额合计（已请款口径）。 */
    @Select("SELECT COALESCE(SUM(settle_amount_minor), 0) FROM payment_intent "
            + "WHERE status IN ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') AND captured_at >= #{since}")
    long sumCapturedSince(@Param("since") LocalDateTime since);

    /** 统计时间窗口内的平台手续费合计。 */
    @Select("SELECT COALESCE(SUM(platform_fee_minor), 0) FROM payment_intent "
            + "WHERE status IN ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') AND captured_at >= #{since}")
    long sumPlatformFeeSince(@Param("since") LocalDateTime since);

    /** 巡检：找出创建时间早于阈值仍未完结的单，喂给异常池。 */
    @Select("SELECT * FROM payment_intent "
            + "WHERE status IN ('CREATED','AUTHORIZING','AUTHORIZED') AND created_at <= #{before}")
    List<PaymentIntent> findStalePending(@Param("before") LocalDateTime before);

    // ---------------------------------------------------------------- 地图流向

    /**
     * 跨境图按国家聚合：只扫当日窗口，不全表加载。
     * 高频造数下当天可能几万笔，地图每秒轮询两次，必须让数据库做聚合而不是把行拉进内存。
     *
     * <p>聚合结果按列别名返回 Map，不用 Object[]：MyBatis 只按列名/别名映射，
     * 下标式取值在换驱动、换列顺序时会静默错位。
     */
    @Select("""
            <script>
            SELECT country AS country, COUNT(*) AS txCount, COALESCE(SUM(settle_amount_minor), 0) AS amountMinor,
                   MAX(captured_at) AS latestAt
            FROM payment_intent
            WHERE status IN <foreach collection="statuses" item="s" open="(" separator="," close=")">#{s}</foreach>
              AND captured_at &gt;= #{since}
              AND (country IS NULL OR country != 'CN')
              AND (currency IS NULL OR currency != 'CNY')
            GROUP BY country
            </script>
            """)
    List<Map<String, Object>> aggregateCrossByCountry(@Param("since") LocalDateTime since,
                                                      @Param("statuses") Collection<Enums.PaymentStatus> statuses);

    /** 跨境图 KPI：当日在用的结算币种。 */
    @Select("""
            <script>
            SELECT DISTINCT currency FROM payment_intent
            WHERE status IN <foreach collection="statuses" item="s" open="(" separator="," close=")">#{s}</foreach>
              AND captured_at &gt;= #{since}
              AND (country IS NULL OR country != 'CN')
              AND (currency IS NULL OR currency != 'CNY')
            </script>
            """)
    List<String> crossCurrenciesSince(@Param("since") LocalDateTime since,
                                      @Param("statuses") Collection<Enums.PaymentStatus> statuses);

    /** 跨境图逐笔飞线：按请款时间倒序取最近一段，limit 负责截断。 */
    @Select("""
            <script>
            SELECT * FROM payment_intent
            WHERE status IN <foreach collection="statuses" item="s" open="(" separator="," close=")">#{s}</foreach>
              AND captured_at &gt;= #{since}
              AND (country IS NULL OR country != 'CN')
              AND (currency IS NULL OR currency != 'CNY')
            ORDER BY captured_at DESC
            LIMIT #{limit}
            </script>
            """)
    List<PaymentIntent> recentCross(@Param("since") LocalDateTime since,
                                   @Param("statuses") Collection<Enums.PaymentStatus> statuses,
                                   @Param("limit") int limit);

    /**
     * 国内图 KPI：当日本币单的笔数与金额。
     *
     * <p>不按通道过滤。平台自有钱包 CH_CHAIPAY 的付款同样落在 payment_intent 上，
     * 它的网关交易只是同一笔钱在网关侧的视图（out_trade_no = intent_no）；
     * 早先为了躲开重复计数把 CH_CHAIPAY 剔掉、改用网关交易补，结果造数一切到钱包通道，
     * 国内图就只剩停更的历史单。现在统一以支付单为事实，网关侧只补「没有支付单」的 HIS 扫码。
     */
    @Select("""
            <script>
            SELECT COUNT(*) AS txCount, COALESCE(SUM(amount_minor), 0) AS amountMinor FROM payment_intent
            WHERE status IN <foreach collection="statuses" item="s" open="(" separator="," close=")">#{s}</foreach>
              AND captured_at &gt;= #{since}
              AND (country = 'CN' OR currency = 'CNY')
            </script>
            """)
    Map<String, Object> domesticSummary(@Param("since") LocalDateTime since,
                                        @Param("statuses") Collection<Enums.PaymentStatus> statuses);

    /** 国内图逐笔飞线：城市归属靠单号散列，SQL 分不了组，只取最近一段在内存里散列。 */
    @Select("""
            <script>
            SELECT * FROM payment_intent
            WHERE status IN <foreach collection="statuses" item="s" open="(" separator="," close=")">#{s}</foreach>
              AND captured_at &gt;= #{since}
              AND (country = 'CN' OR currency = 'CNY')
            ORDER BY captured_at DESC
            LIMIT #{limit}
            </script>
            """)
    List<PaymentIntent> recentDomestic(@Param("since") LocalDateTime since,
                                       @Param("statuses") Collection<Enums.PaymentStatus> statuses,
                                       @Param("limit") int limit);
}
