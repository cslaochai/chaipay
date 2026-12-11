package com.chaipay.open.wallet.account.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
@Entity
@Table(name = "pay_recharge_order",
        uniqueConstraints = @UniqueConstraint(name = "uk_recharge_no", columnNames = {"recharge_no"}),
        indexes = @Index(name = "idx_recharge_account", columnList = "account_no,id"))
@Getter
@Setter
@NoArgsConstructor
public class PayRechargeOrder {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 充值单号。 */
    @Column(name = "recharge_no", nullable = false, length = 40)
    private String rechargeNo;

    /** 入账账户号。 */
    @Column(name = "account_no", nullable = false, length = 40)
    private String accountNo;

    /** 充值金额，最小货币单位。 */
    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    /** 币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** BANK_SIM 模拟银行转账 / CARD_SIM 模拟快捷充值 / ADMIN 运营手工补单 */
    @Column(nullable = false, length = 16)
    private String channel;

    /** PENDING / SUCCESS / CLOSED / FAILED */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.RechargeStatus status = Enums.RechargeStatus.PENDING;

    /** 渠道侧流水号，回调带回来用于二次核对，防「拿 A 单的回调给 B 单入账」 */
    @Column(name = "channel_txn_no", length = 64)
    private String channelTxnNo;

    /** 支付截止时间，过期未付自动关闭。 */
    @Column(name = "expire_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expireAt;

    /** 支付成功时间。 */
    @Column(name = "paid_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime paidAt;

    /** 关闭原因。 */
    @Column(name = "close_reason", length = 120)
    private String closeReason;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
