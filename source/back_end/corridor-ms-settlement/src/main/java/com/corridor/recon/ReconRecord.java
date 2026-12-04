package com.corridor.recon;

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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 一条对账结果。差错不「调平」，只标记状态并挂账等人工处理——
 * 直接把差异抹掉是最典型的掩盖事故。
 */
@Entity
@Table(name = "recon_record",
        uniqueConstraints = @UniqueConstraint(name = "uk_recon_id", columnNames = {"recon_id"}),
        indexes = @Index(name = "idx_recon_date", columnList = "recon_date"))
@Getter
@Setter
@NoArgsConstructor
public class ReconRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recon_id", nullable = false, length = 50)
    private String reconId;

    @Column(nullable = false)
    private LocalDate reconDate;

    @Column(nullable = false, length = 40)
    private String channelCode;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(length = 64)
    private String channelRef;

    @Column(length = 40)
    private String intentNo;

    @Column(length = 40)
    private String attemptNo;

    @Column(nullable = false)
    private long internalAmountMinor;

    @Column(nullable = false)
    private long channelAmountMinor;

    @Column(nullable = false)
    private long internalFeeMinor;

    @Column(nullable = false)
    private long channelFeeMinor;

    @Column(nullable = false)
    private long diffMinor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.ReconStatus status;

    @Column(length = 200)
    private String remark;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime resolvedAt;
}
