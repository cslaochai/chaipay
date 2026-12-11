package com.chaipay.open.wallet.account.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.open.wallet.account.entity.PayWithdrawOrder;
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
 * 出款单仓储：按出款单号查单，分页列出与按状态统计。
 */

public interface PayWithdrawOrderRepository extends JpaRepository<PayWithdrawOrder, Long> {

    Optional<PayWithdrawOrder> findByWithdrawNo(String withdrawNo);

    Page<PayWithdrawOrder> findAllByOrderByIdDesc(Pageable pageable);

    Page<PayWithdrawOrder> findByAccountNoOrderByIdDesc(String accountNo, Pageable pageable);

    List<PayWithdrawOrder> findByStatusIn(List<Enums.WithdrawStatus> statuses);

    /**
     * 出款结果也要幂等：银行回调重发是常态。
     * 只有还在途的单能被改成终态，重复回调返回 0，走「已处理」分支。
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayWithdrawOrder w set w.status = :target, w.channelTxnNo = :channelTxnNo, "
            + "w.finishedAt = :finishedAt where w.withdrawNo = :withdrawNo and w.status in :fromStatuses")
    int finish(@Param("withdrawNo") String withdrawNo,
               @Param("target") Enums.WithdrawStatus target,
               @Param("channelTxnNo") String channelTxnNo,
               @Param("finishedAt") LocalDateTime finishedAt,
               @Param("fromStatuses") List<Enums.WithdrawStatus> fromStatuses);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PayWithdrawOrder w set w.status = :processing where w.withdrawNo = :withdrawNo "
            + "and w.status = :applied")
    int markProcessing(@Param("withdrawNo") String withdrawNo,
                       @Param("processing") Enums.WithdrawStatus processing,
                       @Param("applied") Enums.WithdrawStatus applied);
}
