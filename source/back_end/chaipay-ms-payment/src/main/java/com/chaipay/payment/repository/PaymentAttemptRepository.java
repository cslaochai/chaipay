package com.chaipay.payment.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.payment.entity.PaymentAttempt;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 渠道尝试仓储：按 intent 查链路、按状态取待处理记录。
 */
public interface PaymentAttemptRepository extends BaseRepository<PaymentAttempt> {

    /** 某笔支付意图下的全部渠道尝试，按主键升序。 */
    default List<PaymentAttempt> findByIntentNoOrderByIdAsc(String intentNo) {
        return selectList(Wrappers.<PaymentAttempt>lambdaQuery()
                .eq(PaymentAttempt::getIntentNo, intentNo)
                .orderByAsc(PaymentAttempt::getId));
    }

    /** 按尝试号查询。 */
    default Optional<PaymentAttempt> findByAttemptNo(String attemptNo) {
        return Optional.ofNullable(selectOne(Wrappers.<PaymentAttempt>lambdaQuery()
                .eq(PaymentAttempt::getAttemptNo, attemptNo)));
    }

    /**
     * 按渠道流水号反查：银行回调只带授权号，平台要翻回自己的支付单。
     *
     * <p>同一授权号理论上唯一，取一条即可；若历史上出现过重复，取最早的一条，
     * 保证同一笔拒付每次都落到同一个支付单上。
     *
     * @param channelRef 渠道流水号
     * @return 渠道尝试
     */
    default Optional<PaymentAttempt> findByChannelRef(String channelRef) {
        return selectList(Wrappers.<PaymentAttempt>lambdaQuery()
                .eq(PaymentAttempt::getChannelRef, channelRef)
                .orderByAsc(PaymentAttempt::getId)).stream().findFirst();
    }

    /** 后台列表：新记录在前。 */
    default List<PaymentAttempt> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<PaymentAttempt>lambdaQuery().orderByDesc(PaymentAttempt::getId));
    }

    /** 取某状态的全部尝试，用于补偿与统计。 */
    default List<PaymentAttempt> findByStatusOrderByIdAsc(Enums.AttemptStatus status) {
        return selectList(Wrappers.<PaymentAttempt>lambdaQuery()
                .eq(PaymentAttempt::getStatus, status)
                .orderByAsc(PaymentAttempt::getId));
    }

    /** 某状态的尝试笔数。 */
    default long countByStatus(Enums.AttemptStatus status) {
        Long total = selectCount(Wrappers.<PaymentAttempt>lambdaQuery().eq(PaymentAttempt::getStatus, status));
        return total == null ? 0L : total;
    }

    /** 取某状态下尚未结算的尝试，跑批时用。 */
    default List<PaymentAttempt> findBySettledFalseAndStatusOrderByIdAsc(Enums.AttemptStatus status) {
        return selectList(Wrappers.<PaymentAttempt>lambdaQuery()
                .eq(PaymentAttempt::isSettled, false)
                .eq(PaymentAttempt::getStatus, status)
                .orderByAsc(PaymentAttempt::getId));
    }

    /** 按时间窗口取尝试，日报与监控用。 */
    default List<PaymentAttempt> findByCreatedAtBetweenOrderByIdAsc(LocalDateTime from, LocalDateTime to) {
        return selectList(Wrappers.<PaymentAttempt>lambdaQuery()
                .ge(PaymentAttempt::getCreatedAt, from)
                .lt(PaymentAttempt::getCreatedAt, to)
                .orderByAsc(PaymentAttempt::getId));
    }

    /** 某状态且未结算的笔数。 */
    default long countByStatusAndSettledFalse(Enums.AttemptStatus status) {
        Long total = selectCount(Wrappers.<PaymentAttempt>lambdaQuery()
                .eq(PaymentAttempt::getStatus, status)
                .eq(PaymentAttempt::isSettled, false));
        return total == null ? 0L : total;
    }

    /** 某状态在时间窗口内的数量：首页「今日待处理」只看当天，不累计历史。 */
    default long countByStatusAndCreatedAtAfter(Enums.AttemptStatus status, LocalDateTime since) {
        Long total = selectCount(Wrappers.<PaymentAttempt>lambdaQuery()
                .eq(PaymentAttempt::getStatus, status)
                .gt(PaymentAttempt::getCreatedAt, since));
        return total == null ? 0L : total;
    }

    /**
     * 看板：时间窗口内的尝试总数与成功数，一条 SQL 出结果。
     *
     * <p>成功率的分子分母同源，避免两次查询之间落进新尝试导致分子大于分母。
     */
    @Select("SELECT COUNT(*) AS total, "
            + "COALESCE(SUM(CASE WHEN status = 'SUCCEEDED' THEN 1 ELSE 0 END), 0) AS succeeded "
            + "FROM payment_attempt WHERE created_at >= #{from} AND created_at < #{to}")
    Map<String, Object> summarizeBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /**
     * 异常池：一次取回这批支付单下所有「结果未知 / 3DS 挂起」的尝试，替代逐单查询。
     *
     * @param intentNos 支付单号集合，调用方保证非空
     * @return 相关尝试
     */
    @Select("<script>SELECT * FROM payment_attempt WHERE intent_no IN "
            + "<foreach collection='intentNos' item='no' open='(' separator=',' close=')'>#{no}</foreach> "
            + "AND status IN ('TIMEOUT_UNKNOWN', 'PENDING_3DS')</script>")
    List<PaymentAttempt> findRiskAttempts(@Param("intentNos") List<String> intentNos);
}
