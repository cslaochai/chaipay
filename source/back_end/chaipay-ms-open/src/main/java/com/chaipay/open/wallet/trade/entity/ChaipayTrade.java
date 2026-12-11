package com.chaipay.open.wallet.trade.entity;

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

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 应用编号，区分同一商户的不同应用。 */
    @Column(name = "app_id", nullable = false, length = 32)
    private String appId;

    /** 商户订单号，商户侧唯一，幂等靠它。 */
    @Column(name = "out_trade_no", nullable = false, length = 64)
    private String outTradeNo;

    /** 平台交易号，对外展示与查单用。 */
    @Column(name = "trade_no", nullable = false, length = 64)
    private String tradeNo;

    /** 商户号。 */
    @Column(nullable = false, length = 40)
    private String merchantNo;

    /** 商品标题。 */
    @Column(nullable = false, length = 128)
    private String subject;

    /** 交易金额，最小单位 */
    @Column(nullable = false)
    private long amountMinor;

    /** 币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 交易状态：待支付 / 已支付 / 已关闭 / 已退款（协议原词，对外原样输出）。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.ChaipayTradeStatus status = Enums.ChaipayTradeStatus.WAIT_BUYER_PAY;

    /** 付款方标识。 */
    @Column(name = "buyer_id", length = 64)
    private String buyerId;

    /** 收银台地址，用于扫码或跳转。 */
    @Column(name = "qr_code", length = 300)
    private String qrCode;

    /** 异步通知地址，支付成功后回调。 */
    @Column(name = "notify_url", length = 300)
    private String notifyUrl;

    /** 已退金额，最小货币单位。 */
    @Column(name = "refunded_amount_minor", nullable = false)
    private long refundedAmountMinor = 0;

    /**
     * 商户侧是否已把「已付款」落进本地账。网关的 trade_status 只说明买家付了，
     * 不说明商户入账了 —— 这两个状态混用，通知就会在「已付但没入账」时被误判成重复通知。
     */
    @Column(name = "applied")
    private Boolean applied = Boolean.FALSE;

    /**
     * 是否已入账，已入账的交易才能退款。
     */
    public boolean isApplied() {
        return applied != null && applied;
    }

    /** 支付成功时间。 */
    @Column(name = "paid_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime paidAt;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();

    /**
     * 是否已支付成功。
     */
    public boolean paid() {
        return status == Enums.ChaipayTradeStatus.TRADE_SUCCESS
                || status == Enums.ChaipayTradeStatus.TRADE_FINISHED;
    }

    /**
     * 剩余可退金额 = 实收 - 已退。
     */
    public long refundableMinor() {
        return amountMinor - refundedAmountMinor;
    }
}
