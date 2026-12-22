package com.chaipay.payment.repository;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.payment.entity.Refund;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 退款单仓储。
 */
public interface RefundRepository extends BaseRepository<Refund> {

    /** 某笔支付意图下的全部退款，按主键升序。 */
    default List<Refund> findByIntentNoOrderByIdAsc(String intentNo) {
        return selectList(Wrappers.<Refund>lambdaQuery()
                .eq(Refund::getIntentNo, intentNo)
                .orderByAsc(Refund::getId));
    }

    /** 后台列表：新退款在前。 */
    default List<Refund> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<Refund>lambdaQuery().orderByDesc(Refund::getId));
    }

    /** 按退款单号取单，审批执行与驳回都靠它回查。 */
    default Refund findByRefundNo(String refundNo) {
        return selectOne(Wrappers.<Refund>lambdaQuery().eq(Refund::getRefundNo, refundNo));
    }

    /** 商户端列表：只看自己的退款。 */
    default List<Refund> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<Refund>lambdaQuery()
                .eq(Refund::getMerchantNo, merchantNo)
                .orderByDesc(Refund::getId));
    }

    /**
     * 退款列表：商户号与状态都下推到 SQL，只取最近 N 条。
     *
     * <p>原来是无条件全表查出再 stream 过滤，退款单涨到几万条后每次打开页面都在搬整表。
     *
     * @param merchantNo 商户号，可空
     * @param status     退款状态，可空
     * @param limit      返回条数
     * @return 退款单
     */
    default List<Refund> findRecent(String merchantNo, Enums.RefundStatus status, int limit) {
        return selectList(Wrappers.<Refund>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), Refund::getMerchantNo, merchantNo)
                .eq(status != null, Refund::getStatus, status)
                .orderByDesc(Refund::getId)
                .last("LIMIT " + limit));
    }

    /** 看板：时间窗口内真正退出去的钱，待审批的 CREATED 单不算退款笔数。 */
    default long countCreatedBetween(LocalDateTime from, LocalDateTime to) {
        Long total = selectCount(Wrappers.<Refund>lambdaQuery()
                .eq(Refund::getStatus, Enums.RefundStatus.SUCCEEDED)
                .ge(Refund::getCreatedAt, from)
                .lt(Refund::getCreatedAt, to));
        return total == null ? 0L : total;
    }

    /**
     * 运营台退款列表：分页下推，退款单号、原交易号、商户号、状态、时间窗口都在库里过滤。
     *
     * @param merchantNo 商户号，可空
     * @param status     状态，null 不过滤
     * @param refundNo   退款单号，精确匹配，可空
     * @param intentNo   原交易单号，精确匹配，可空
     * @param since      发起时间下界，null 不过滤
     * @param page       分页
     * @return 分页结果
     */
    default IPage<Refund> searchPage(String merchantNo, Enums.RefundStatus status, String refundNo,
                                     String intentNo, LocalDateTime since, Page<Refund> page) {
        return selectPage(page, Wrappers.<Refund>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), Refund::getMerchantNo, merchantNo)
                .eq(status != null, Refund::getStatus, status)
                .eq(refundNo != null && !refundNo.isBlank(), Refund::getRefundNo, refundNo)
                .eq(intentNo != null && !intentNo.isBlank(), Refund::getIntentNo, intentNo)
                .ge(since != null, Refund::getCreatedAt, since)
                .orderByDesc(Refund::getId));
    }

    /** 日对账单：按币种汇总退款笔数与退款金额，只算已成功的退款。 */
    @Select("SELECT currency AS currency, COUNT(*) AS refundCount, "
            + "COALESCE(SUM(amount_minor), 0) AS refundMinor FROM refund "
            + "WHERE status = 'SUCCEEDED' AND created_at >= #{from} AND created_at < #{to} GROUP BY currency")
    List<Map<String, Object>> billRefundTotals(@Param("from") LocalDateTime from,
                                               @Param("to") LocalDateTime to);

    /**
     * 退款概览：时间窗口内的总笔数、成功、失败、已创建与退款金额。
     *
     * <p>列表分页后，页头的汇总不能再拿「当前页这 20 条」去数，必须单独在库里聚合。
     *
     * @param from 起始时间（含）
     * @return 汇总列
     */
    @Select("SELECT COUNT(*) AS total, "
            + "COALESCE(SUM(CASE WHEN status = 'SUCCEEDED' THEN 1 ELSE 0 END), 0) AS succeeded, "
            + "COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed, "
            + "COALESCE(SUM(CASE WHEN status = 'CREATED' THEN 1 ELSE 0 END), 0) AS created, "
            + "COALESCE(SUM(CASE WHEN status = 'SUCCEEDED' THEN amount_minor ELSE 0 END), 0) AS amountMinor "
            + "FROM refund WHERE created_at >= #{from}")
    Map<String, Object> summary(@Param("from") LocalDateTime from);

    /**
     * 商户门户：某商户从某时刻起的退款笔数与结算金额，一条 SQL 汇总。
     *
     * <p>原来是把该商户全部退款查出来再逐条判断时间，退款越攒越多，首页就越慢。
     *
     * @param merchantNo 商户号
     * @param since      起始时间（含）
     * @return cnt / amount
     */
    @org.apache.ibatis.annotations.Select("SELECT COUNT(*) AS cnt, "
            + "COALESCE(SUM(settle_amount_minor), 0) AS amount FROM refund "
            + "WHERE merchant_no = #{merchantNo} AND status = 'SUCCEEDED' AND created_at >= #{since}")
    Map<String, Object> summarizeSince(@Param("merchantNo") String merchantNo,
                                       @Param("since") LocalDateTime since);

    /** 异常池：失败且早于给定时间的退款，库内过滤并截断。 */
    default List<Refund> findFailedBefore(LocalDateTime cut, int limit) {
        return selectList(Wrappers.<Refund>lambdaQuery()
                .eq(Refund::getStatus, Enums.RefundStatus.FAILED)
                .lt(Refund::getCreatedAt, cut)
                .orderByDesc(Refund::getId)
                .last("LIMIT " + limit));
    }
}
