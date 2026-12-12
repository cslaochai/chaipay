package com.chaipay.open.wallet.account.repository;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.open.wallet.account.entity.PayRechargeOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 充值单仓储：按充值单号查单，分页列出与按状态统计。
 */
public interface PayRechargeOrderRepository extends BaseRepository<PayRechargeOrder> {

    /** 按充值单号查询。 */
    default Optional<PayRechargeOrder> findByRechargeNo(String rechargeNo) {
        return Optional.ofNullable(selectOne(Wrappers.<PayRechargeOrder>lambdaQuery()
                .eq(PayRechargeOrder::getRechargeNo, rechargeNo)));
    }

    /** 全量充值单，分页。 */
    default IPage<PayRechargeOrder> findAllByOrderByIdDesc(Page<PayRechargeOrder> page) {
        return selectPage(page, Wrappers.<PayRechargeOrder>lambdaQuery()
                .orderByDesc(PayRechargeOrder::getId));
    }

    /** 某账户的充值单，分页。 */
    default IPage<PayRechargeOrder> findByAccountNoOrderByIdDesc(String accountNo, Page<PayRechargeOrder> page) {
        return selectPage(page, Wrappers.<PayRechargeOrder>lambdaQuery()
                .eq(PayRechargeOrder::getAccountNo, accountNo)
                .orderByDesc(PayRechargeOrder::getId));
    }

    /** 某状态下已过期的单，供关单任务扫描。 */
    default List<PayRechargeOrder> findByStatusAndExpireAtBefore(Enums.RechargeStatus status, LocalDateTime time) {
        return selectList(Wrappers.<PayRechargeOrder>lambdaQuery()
                .eq(PayRechargeOrder::getStatus, status)
                .lt(PayRechargeOrder::getExpireAt, time));
    }

    /**
     * 入账的幂等闸门：只有 PENDING 且未过期的单能被改成 SUCCESS，返回 1 才允许加钱。
     * 重复回调、并发回调都会有一条拿到 0，直接当作「已处理」返回成功即可，绝不重复入账。
     */
    @Update("UPDATE pay_recharge_order SET status = #{success}, paid_at = #{paidAt}, "
            + "channel_txn_no = #{channelTxnNo} WHERE recharge_no = #{rechargeNo} "
            + "AND status = #{pending} AND expire_at > #{paidAt}")
    int markSuccess(@Param("rechargeNo") String rechargeNo,
                    @Param("channelTxnNo") String channelTxnNo,
                    @Param("paidAt") LocalDateTime paidAt,
                    @Param("pending") Enums.RechargeStatus pending,
                    @Param("success") Enums.RechargeStatus success);

    /** 关单：只允许把仍在 PENDING 的单置为关闭。 */
    @Update("UPDATE pay_recharge_order SET status = #{closed}, close_reason = #{reason} "
            + "WHERE recharge_no = #{rechargeNo} AND status = #{pending}")
    int closePending(@Param("rechargeNo") String rechargeNo,
                     @Param("reason") String reason,
                     @Param("pending") Enums.RechargeStatus pending,
                     @Param("closed") Enums.RechargeStatus closed);

    /** 日累计限额统计口径：按入账时间算，不按创建时间，否则跨零点的大额单会被算到前一天 */
    @Select("SELECT COALESCE(SUM(amount_minor), 0) FROM pay_recharge_order "
            + "WHERE account_no = #{accountNo} AND status = #{success} "
            + "AND paid_at >= #{from} AND paid_at < #{to}")
    long sumSuccessBetween(@Param("accountNo") String accountNo,
                           @Param("success") Enums.RechargeStatus success,
                           @Param("from") LocalDateTime from,
                           @Param("to") LocalDateTime to);
}
