package com.chaipay.payment.entity;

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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付意图 = 商户的一笔收款诉求。重试只新增 attempt，intentNo 对商户恒定不变。
 */
@Entity
@Table(name = "payment_intent",
        uniqueConstraints = @UniqueConstraint(name = "uk_intent_no", columnNames = {"intent_no"}),
        indexes = {
                @Index(name = "idx_intent_merchant", columnList = "merchant_no"),
                @Index(name = "idx_intent_status", columnList = "status")
        })
@Getter
@Setter
@NoArgsConstructor
public class PaymentIntent {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "intent_no", nullable = false, length = 40)
    private String intentNo;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    @Column(nullable = false, length = 80)
    private String merchantName;

    /** 商户订单号，幂等校验的一部分 */
    @Column(nullable = false, length = 80)
    private String orderNo;

    /** 交易金额，交易币种最小单位。 */
    @Column(nullable = false)
    private long amountMinor;

    /** 交易币种，ISO 4217。 */
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 3)
    private String settleCurrency;

    /** 结算金额在捕获时锁定，避免汇率漂移影响账务 */
    @Column(nullable = false)
    private long settleAmountMinor;

    /** 商户手续费：按结算金额计，含固定费。 */
    @Column(nullable = false)
    private long feeMinor;

    /** 渠道成本，按通道成本价计。 */
    @Column(nullable = false)
    private long channelCostMinor;

    /** 平台毛利 = 手续费 - 渠道成本，负毛利时置 0。 */
    @Column(nullable = false)
    private long platformFeeMinor;

    @Column(length = 40)
    private String fxQuoteNo;

    @Column(precision = 18, scale = 6)
    private BigDecimal fxRate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.PaymentStatus status = Enums.PaymentStatus.CREATED;

    /** AUTO：授权成功即请款；MANUAL：等商户显式 capture */
    @Column(nullable = false, length = 10)
    private String captureMode = "AUTO";

    @Column(length = 2)
    private String country;

    @Column(length = 20)
    private String paymentMethod;

    @Column(length = 8)
    private String cardBin;

    @Enumerated(EnumType.STRING)
    @Column(length = 12)
    private Enums.RiskDecision riskDecision;

    @Column(length = 200)
    private String riskReason;

    /** 实际成交通道编码。 */
    @Column(length = 40)
    private String channelCode;

    /** 已退款金额，用于判断全额退款还是部分退款。 */
    @Column(nullable = false)
    private long refundedAmountMinor;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime capturedAt;

    @Column(length = 200)
    private String failReason;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 最后更新时间，异常池按它判断「卡了多久」。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();
}
