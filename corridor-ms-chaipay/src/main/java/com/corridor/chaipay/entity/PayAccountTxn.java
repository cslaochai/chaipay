package com.corridor.chaipay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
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
@Entity
@Table(name = "pay_account_txn",
        indexes = {
                @Index(name = "idx_pay_txn_account", columnList = "account_no,id"),
                @Index(name = "idx_pay_txn_biz", columnList = "biz_no")
        })
@Getter
@Setter
@NoArgsConstructor
public class PayAccountTxn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "txn_no", nullable = false, length = 40)
    private String txnNo;

    @Column(name = "account_no", nullable = false, length = 40)
    private String accountNo;

    /** RECHARGE / PAY / FREEZE / UNFREEZE / WITHDRAW / WITHDRAW_REFUND / WITHDRAW_FEE */
    @Column(name = "biz_type", nullable = false, length = 24)
    private String bizType;

    /** IN 增加账户资金、OUT 减少账户资金 */
    @Column(nullable = false, length = 8)
    private String direction;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    /** 变动后的可用余额，写死在流水里，事后改余额也骗不过对账 */
    @Column(name = "available_after_minor", nullable = false)
    private long availableAfterMinor;

    @Column(name = "frozen_after_minor", nullable = false)
    private long frozenAfterMinor;

    /** 关联业务单号：rechargeNo / withdrawNo / outTradeNo */
    @Column(name = "biz_no", nullable = false, length = 64)
    private String bizNo;

    @Column(length = 120)
    private String remark;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
