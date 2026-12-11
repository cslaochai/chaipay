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

import java.time.LocalDateTime;

/**
 * 结算暂扣：把商户待结算里的一部分先按住，等风险观察期过了再放。
 * 滚动保证金按笔留存，拒付/风控冻结走同一张表，只是 hold_type 不同。
 */
@Entity
@Table(name = "settlement_hold",
        uniqueConstraints = @UniqueConstraint(name = "uk_settlement_hold_hold_no", columnNames = "hold_no"),
        indexes = @Index(name = "idx_settlement_hold_merchant_no", columnList = "merchant_no"))
@Getter
@Setter
@NoArgsConstructor
public class SettlementHold {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 暂扣号。 */
    @Column(name = "hold_no", nullable = false, length = 40)
    private String holdNo;

    /** 商户号。 */
    @Column(name = "merchant_no", nullable = false, length = 40)
    private String merchantNo;

    /** 类型：RISK 风控 / DISPUTE 拒付 / RESERVE 保证金 / MANUAL 人工。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "hold_type", nullable = false, length = 24)
    private Enums.HoldType holdType = Enums.HoldType.RESERVE;

    /** 金额（分）。 */
    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    /** 币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 原因，跑批计提时带上批次号，便于幂等判断与对账追溯。 */
    @Column(nullable = false, length = 300)
    private String reason;

    /** 状态：HOLDING 在扣 / RELEASED 已释放。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.HoldStatus status = Enums.HoldStatus.HOLDING;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
