package com.chaipay.open.wallet.account.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 提现单：钱从余额回到银行卡，天然是跨日动作，所以状态里必须有「在途」。
 *
 * <p>申请时就把钱从可用挪到冻结（不是扣掉），出款成功才真正销账；
 * 出款失败必须原路退回可用，包括手续费——手续费先收后退，账上才平。
 */
@TableName("pay_withdraw_order")
@Getter
@Setter
@NoArgsConstructor
public class PayWithdrawOrder {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 出款单号。 */
    @TableField("withdraw_no")
    private String withdrawNo;

    /** 出款账户号。 */
    @TableField("account_no")
    private String accountNo;

    /** 出款本金（分） */
    @TableField("amount_minor")
    private long amountMinor;

    /** 手续费（分），单独记一笔收入，不从本金里暗扣 */
    @TableField("fee_minor")
    private long feeMinor;

    /** 币种。 */
    private String currency;

    /** APPLIED 已受理 / PROCESSING 银行处理中 / SUCCESS 已到账 / FAILED 出款失败 */
    private Enums.WithdrawStatus status = Enums.WithdrawStatus.APPLIED;

    /** 预计到账日：T+1 */
    @TableField("arrive_date")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate arriveDate;

    /** 银行流水号，出款成功后回填。 */
    @TableField("channel_txn_no")
    private String channelTxnNo;

    /** 失败或退票原因。 */
    @TableField("fail_reason")
    private String failReason;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 完成时间。 */
    @TableField("finished_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishedAt;
}
