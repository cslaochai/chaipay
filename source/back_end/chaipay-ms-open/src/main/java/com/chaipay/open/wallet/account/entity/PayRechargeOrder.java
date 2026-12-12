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

import java.time.LocalDateTime;

/**
 * 充值单：一笔「外部钱进来」的业务单据。
 *
 * <p>状态机 PENDING → SUCCESS / CLOSED，单向不可回退。回调可能重复、可能迟到：
 * 重复回调靠状态 CAS 挡掉，迟到回调靠 expireAt 判断——超过有效期还来确认的一律拒绝，
 * 否则运营对完账第二天又冒出一笔入金，账就永远对不平。
 */
@TableName("pay_recharge_order")
@Getter
@Setter
@NoArgsConstructor
public class PayRechargeOrder {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 充值单号。 */
    @TableField("recharge_no")
    private String rechargeNo;

    /** 入账账户号。 */
    @TableField("account_no")
    private String accountNo;

    /** 充值金额，最小货币单位。 */
    @TableField("amount_minor")
    private long amountMinor;

    /** 币种。 */
    private String currency;

    /** BANK_SIM 模拟银行转账 / CARD_SIM 模拟快捷充值 / ADMIN 运营手工补单 */
    private String channel;

    /** PENDING / SUCCESS / CLOSED / FAILED */
    private Enums.RechargeStatus status = Enums.RechargeStatus.PENDING;

    /** 渠道侧流水号，回调带回来用于二次核对，防「拿 A 单的回调给 B 单入账」 */
    @TableField("channel_txn_no")
    private String channelTxnNo;

    /** 支付截止时间，过期未付自动关闭。 */
    @TableField("expire_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expireAt;

    /** 支付成功时间。 */
    @TableField("paid_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime paidAt;

    /** 关闭原因。 */
    @TableField("close_reason")
    private String closeReason;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
