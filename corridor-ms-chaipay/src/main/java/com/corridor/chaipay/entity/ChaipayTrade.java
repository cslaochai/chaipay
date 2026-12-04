package com.corridor.chaipay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * chaipay 平台侧的交易单。一张码对应一条：out_trade_no 是商户订单号（本项目就是 intentNo），
 * trade_no 是平台生成的交易号，两者一一对应，退款、查单、对账都靠这对键。
 */
@Entity
@Table(name = "chaipay_trade",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_cp_out_trade_no", columnNames = {"out_trade_no"}),
                @UniqueConstraint(name = "uk_cp_trade_no", columnNames = {"trade_no"})
        },
        indexes = @Index(name = "idx_cp_paid_at", columnList = "paid_at"))
@Getter
@Setter
@NoArgsConstructor
public class ChaipayTrade {

    public static final String WAIT_BUYER_PAY = "WAIT_BUYER_PAY";
    public static final String TRADE_SUCCESS = "TRADE_SUCCESS";
    public static final String TRADE_CLOSED = "TRADE_CLOSED";
    public static final String TRADE_FINISHED = "TRADE_FINISHED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "app_id", nullable = false, length = 32)
    private String appId;

    @Column(name = "out_trade_no", nullable = false, length = 64)
    private String outTradeNo;

    @Column(name = "trade_no", nullable = false, length = 64)
    private String tradeNo;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    @Column(nullable = false, length = 128)
    private String subject;

    /** 交易金额，最小单位 */
    @Column(nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 20)
    private String status = WAIT_BUYER_PAY;

    @Column(name = "buyer_id", length = 64)
    private String buyerId;

    @Column(name = "qr_code", length = 300)
    private String qrCode;

    @Column(name = "notify_url", length = 300)
    private String notifyUrl;

    @Column(name = "refunded_amount_minor", nullable = false)
    private long refundedAmountMinor = 0;

    /**
     * 商户侧是否已把「已付款」落进本地账。网关的 trade_status 只说明买家付了，
     * 不说明商户入账了 —— 这两个状态混用，通知就会在「已付但没入账」时被误判成重复通知。
     */
    @Column(name = "applied")
    private Boolean applied = Boolean.FALSE;

    public boolean isApplied() {
        return applied != null && applied;
    }

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public boolean paid() {
        return TRADE_SUCCESS.equals(status) || TRADE_FINISHED.equals(status);
    }

    public long refundableMinor() {
        return amountMinor - refundedAmountMinor;
    }
}
