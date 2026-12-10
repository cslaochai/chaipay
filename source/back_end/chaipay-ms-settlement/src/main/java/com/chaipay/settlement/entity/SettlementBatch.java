package com.chaipay.settlement.entity;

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

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 批次号，按结算日 + 渠道 + 币种生成。 */
    @Column(name = "batch_no", nullable = false, length = 50)
    private String batchNo;

    /** 渠道编码。 */
    @Column(nullable = false, length = 40)
    private String channelCode;

    /** 渠道名称。 */
    @Column(nullable = false, length = 80)
    private String channelName;

    /** 结算日。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate settleDate;

    /** 币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 批次交易总额。 */
    @Column(nullable = false)
    private long grossMinor;

    /** 渠道手续费，清算时直接从应收回款里扣 */
    @Column(nullable = false)
    private long channelCostMinor;

    /** 批次应结净额。 */
    @Column(nullable = false)
    private long netMinor;

    /** 明细笔数。 */
    @Column(nullable = false)
    private int itemCount;

    /** 批次状态。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.SettlementStatus status = Enums.SettlementStatus.CREATED;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
