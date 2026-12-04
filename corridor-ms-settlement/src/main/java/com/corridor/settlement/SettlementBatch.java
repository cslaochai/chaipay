package com.corridor.settlement;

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
 * 清算批次：按「渠道 + 结算币种 + 结算日」聚合，净额 = 总额 - 渠道费。
 */
@Entity
@Table(name = "settlement_batch",
        uniqueConstraints = @UniqueConstraint(name = "uk_batch_no", columnNames = {"batch_no"}),
        indexes = @Index(name = "idx_batch_date", columnList = "settle_date"))
@Getter
@Setter
@NoArgsConstructor
public class SettlementBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_no", nullable = false, length = 50)
    private String batchNo;

    @Column(nullable = false, length = 40)
    private String channelCode;

    @Column(nullable = false, length = 80)
    private String channelName;

    @Column(nullable = false)
    private LocalDate settleDate;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private long grossMinor;

    /** 渠道手续费，清算时直接从应收回款里扣 */
    @Column(nullable = false)
    private long channelCostMinor;

    @Column(nullable = false)
    private long netMinor;

    @Column(nullable = false)
    private int itemCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.SettlementStatus status = Enums.SettlementStatus.CREATED;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
