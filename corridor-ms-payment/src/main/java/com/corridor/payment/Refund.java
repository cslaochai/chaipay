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

import java.time.LocalDateTime;

@Entity
@Table(name = "refund",
        uniqueConstraints = @UniqueConstraint(name = "uk_refund_no", columnNames = {"refund_no"}),
        indexes = @Index(name = "idx_refund_intent", columnList = "intent_no"))
@Getter
@Setter
@NoArgsConstructor
public class Refund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "refund_no", nullable = false, length = 40)
    private String refundNo;

    @Column(nullable = false, length = 40)
    private String intentNo;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    @Column(nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private long settleAmountMinor;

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
    private LocalDateTime createdAt = LocalDateTime.now();
}
