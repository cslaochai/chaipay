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
 * 退款单。退款不是「点一下就完事」，而是一张带金额、手续费冲回、渠道回执的单据，
 * 后续争议举证和账务核对都以它为准。
 */
@Entity
@Table(name = "refund",
        uniqueConstraints = @UniqueConstraint(name = "uk_refund_no", columnNames = {"refund_no"}),
        indexes = @Index(name = "idx_refund_intent", columnList = "intent_no"))
@Getter
@Setter
@NoArgsConstructor
public class Refund {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 退款单号，形如 RFN20261210103012345。 */
    @Column(name = "refund_no", nullable = false, length = 40)
    private String refundNo;

    /** 原支付意图号。 */
    @Column(nullable = false, length = 40)
    private String intentNo;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    @Column(nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    /** 本次退款对应的结算金额（结转前，按比例拆分）。 */
    @Column(nullable = false)
    private long settleAmountMinor;

    /** 本次冲回的手续费。 */
    @Column(nullable = false)
    private long feeMinor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.RefundStatus status;

    @Column(length = 200)
    private String reason;

    @Column(length = 64)
    private String channelRef;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
