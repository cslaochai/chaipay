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

import java.time.LocalDateTime;

/**
 * 单次渠道尝试。一次 intent 可以有 N 条 attempt：
 * 第 1 条超时（unknown）、第 2 条被拒、第 3 条成功，商户看到的仍是同一个 intentNo。
 */
@Entity
@Table(name = "payment_attempt",
        uniqueConstraints = @UniqueConstraint(name = "uk_attempt_no", columnNames = {"attempt_no"}),
        indexes = @Index(name = "idx_attempt_intent", columnList = "intent_no"))
@Getter
@Setter
@NoArgsConstructor
public class PaymentAttempt {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "attempt_no", nullable = false, length = 40)
    private String attemptNo;

    @Column(nullable = false, length = 40)
    private String intentNo;

    /** 本次尝试走的通道编码。 */
    @Column(nullable = false, length = 40)
    private String channelCode;

    @Column(nullable = false, length = 80)
    private String channelName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.AttemptStatus status;

    /** 渠道侧流水号，对账的匹配键 */
    @Column(length = 64)
    private String channelRef;

    @Column(length = 40)
    private String declineCode;

    @Column(length = 200)
    private String message;

    @Column(nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    /** 本次尝试的结算金额。 */
    @Column(nullable = false)
    private long settleAmountMinor;

    @Column(nullable = false)
    private long feeMinor;

    @Column(nullable = false)
    private long channelCostMinor;

    @Column(nullable = false)
    private long platformFeeMinor;

    /** 渠道响应耗时，毫秒；排障与 SLA 统计用。 */
    @Column(nullable = false)
    private int latencyMs;

    /** 路由得分，用于解释「为什么选它」。 */
    @Column(nullable = false)
    private double routeScore;

    @Column(length = 500)
    private String routeReason;

    /** 是否已进入结算批次，防止重复结算。 */
    @Column(nullable = false)
    private boolean settled;

    @Column(length = 40)
    private String settlementBatchNo;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishedAt;
}
