package com.chaipay.open.wallet.account.repository;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.open.wallet.account.entity.PayWithdrawOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 出款单仓储：按出款单号查单，分页列出与按状态统计。
 */
public interface PayWithdrawOrderRepository extends BaseRepository<PayWithdrawOrder> {

    /** 按出款单号查询。 */
    default Optional<PayWithdrawOrder> findByWithdrawNo(String withdrawNo) {
        return Optional.ofNullable(selectOne(Wrappers.<PayWithdrawOrder>lambdaQuery()
                .eq(PayWithdrawOrder::getWithdrawNo, withdrawNo)));
    }

    /** 全量出款单，分页。 */
    default IPage<PayWithdrawOrder> findAllByOrderByIdDesc(Page<PayWithdrawOrder> page) {
        return selectPage(page, Wrappers.<PayWithdrawOrder>lambdaQuery()
                .orderByDesc(PayWithdrawOrder::getId));
    }

    /** 某账户的出款单，分页。 */
    default IPage<PayWithdrawOrder> findByAccountNoOrderByIdDesc(String accountNo, Page<PayWithdrawOrder> page) {
        return selectPage(page, Wrappers.<PayWithdrawOrder>lambdaQuery()
                .eq(PayWithdrawOrder::getAccountNo, accountNo)
                .orderByDesc(PayWithdrawOrder::getId));
    }

    /** 指定状态集合下的出款单，跑批扫描在途单用。 */
    default List<PayWithdrawOrder> findByStatusIn(List<Enums.WithdrawStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return List.of();
        }
        return selectList(Wrappers.<PayWithdrawOrder>lambdaQuery()
                .in(PayWithdrawOrder::getStatus, statuses));
    }

    /**
     * 出款结果也要幂等：银行回调重发是常态。
     * 只有还在途的单能被改成终态，重复回调返回 0，走「已处理」分支。
     */
    @Update("""
            <script>
            UPDATE pay_withdraw_order SET status = #{target}, channel_txn_no = #{channelTxnNo},
                   finished_at = #{finishedAt}
            WHERE withdraw_no = #{withdrawNo}
              AND status IN <foreach collection="fromStatuses" item="s" open="(" separator="," close=")">#{s}</foreach>
            </script>
            """)
    int finish(@Param("withdrawNo") String withdrawNo,
               @Param("target") Enums.WithdrawStatus target,
               @Param("channelTxnNo") String channelTxnNo,
               @Param("finishedAt") LocalDateTime finishedAt,
               @Param("fromStatuses") List<Enums.WithdrawStatus> fromStatuses);

    /** 受理转处理中：只允许 APPLIED 态往前推。 */
    @Update("UPDATE pay_withdraw_order SET status = #{processing} WHERE withdraw_no = #{withdrawNo} "
            + "AND status = #{applied}")
    int markProcessing(@Param("withdrawNo") String withdrawNo,
                       @Param("processing") Enums.WithdrawStatus processing,
                       @Param("applied") Enums.WithdrawStatus applied);
}
