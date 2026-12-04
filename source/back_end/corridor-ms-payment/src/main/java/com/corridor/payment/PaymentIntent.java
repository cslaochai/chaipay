package com.corridor.payment;

import com.corridor.common.Enums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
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
    @GeneratedValue(strategy = GenerationType.IDENTITY)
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

    @Column(nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 3)
    private String settleCurrency;

    /** 结算金额在捕获时锁定，避免汇率漂移影响账务 */
    @Column(nullable = false)
    private long settleAmountMinor;

    @Column(nullable = false)
    private long feeMinor;

    @Column(nullable = false)
    private long channelCostMinor;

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

    @Column(length = 40)
    private String channelCode;

    @Column(nullable = false)
    private long refundedAmountMinor;

    private LocalDateTime capturedAt;

    @Column(length = 200)
    private String failReason;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
}
