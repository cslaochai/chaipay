package com.chaipay.open.wallet.account.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 账户流水，只追加不修改。每条都记「变动后余额」，用于对账时定位到具体那一笔。
 *
 * <p>bizType 取值：RECHARGE 充值、PAY 余额支付、FREEZE 冻结、UNFREEZE 解冻、
 * WITHDRAW 提现出款、WITHDRAW_REFUND 提现失败退回、WITHDRAW_FEE 提现手续费。
 */
@TableName("pay_account_txn")
@Getter
@Setter
@NoArgsConstructor
public class PayAccountTxn {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 流水号。 */
    @TableField("txn_no")
    private String txnNo;

    /** 账户号。 */
    @TableField("account_no")
    private String accountNo;

    /** RECHARGE / PAY / FREEZE / UNFREEZE / WITHDRAW / WITHDRAW_REFUND / WITHDRAW_FEE */
    @TableField("biz_type")
    private String bizType;

    /** IN 增加账户资金、OUT 减少账户资金 */
    private String direction;

    /** 变动金额，最小货币单位，正为入账、负为出账。 */
    @TableField("amount_minor")
    private long amountMinor;

    /** 变动后的可用余额，写死在流水里，事后改余额也骗不过对账 */
    @TableField("available_after_minor")
    private long availableAfterMinor;

    /** 记账后的冻结余额。 */
    @TableField("frozen_after_minor")
    private long frozenAfterMinor;

    /** 关联业务单号：rechargeNo / withdrawNo / outTradeNo */
    @TableField("biz_no")
    private String bizNo;

    /** 备注。 */
    private String remark;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
