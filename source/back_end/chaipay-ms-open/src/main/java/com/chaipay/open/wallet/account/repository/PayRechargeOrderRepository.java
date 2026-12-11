package com.chaipay.open.wallet.account.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.open.wallet.account.entity.PayRechargeOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
/**
 * 充值单仓储：按充值单号查单，分页列出与按状态统计。
 */

public interface PayRechargeOrderRepository extends JpaRepository<PayRechargeOrder, Long> {

    Optional<PayRechargeOrder> findByRechargeNo(String rechargeNo);

    Page<PayRechargeOrder> findAllByOrderByIdDesc(Pageable pageable);

    Page<PayRechargeOrder> findByAccountNoOrderByIdDesc(String accountNo, Pageable pageable);

    List<PayRechargeOrder> findByStatusAndExpireAtBefore(Enums.RechargeStatus status, LocalDateTime time);

    /**
     * 入账的幂等闸门：只有 PENDING 且未过期的单能被改成 SUCCESS，返回 1 才允许加钱。
     * 重复回调、并发回调都会有一条拿到 0，直接当作「已处理」返回成功即可，绝不重复入账。
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayRechargeOrder r set r.status = :success, r.paidAt = :paidAt, "
            + "r.channelTxnNo = :channelTxnNo where r.rechargeNo = :rechargeNo "
            + "and r.status = :pending and r.expireAt > :paidAt")
    int markSuccess(@Param("rechargeNo") String rechargeNo,
                    @Param("channelTxnNo") String channelTxnNo,
                    @Param("paidAt") LocalDateTime paidAt,
                    @Param("pending") Enums.RechargeStatus pending,
                    @Param("success") Enums.RechargeStatus success);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayRechargeOrder r set r.status = :closed, r.closeReason = :reason "
            + "where r.rechargeNo = :rechargeNo and r.status = :pending")
    int closePending(@Param("rechargeNo") String rechargeNo,
                     @Param("reason") String reason,
                     @Param("pending") Enums.RechargeStatus pending,
                     @Param("closed") Enums.RechargeStatus closed);

    /** 日累计限额统计口径：按入账时间算，不按创建时间，否则跨零点的大额单会被算到前一天 */
    @Query("select coalesce(sum(r.amountMinor), 0) from PayRechargeOrder r "
            + "where r.accountNo = :accountNo and r.status = :success and r.paidAt >= :from and r.paidAt < :to")
    long sumSuccessBetween(@Param("accountNo") String accountNo,
                           @Param("success") Enums.RechargeStatus success,
                           @Param("from") LocalDateTime from,
                           @Param("to") LocalDateTime to);
}
