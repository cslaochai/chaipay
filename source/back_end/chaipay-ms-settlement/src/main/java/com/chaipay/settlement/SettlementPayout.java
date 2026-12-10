package com.chaipay.settlement;

import com.chaipay.common.id.SnowflakeId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 商户出款单：一次打款指令。
 * 状态机 CALCULATED → SUBMITTED → SUCCESS / FAILED / RETURNED，
 * 净额永远等于账本可打款余额，明细解释它是由哪些交易、费用、调账凑出来的。
 */
@Entity
@Table(name = "settlement_payout",
        uniqueConstraints = @UniqueConstraint(name = "uk_payout_no", columnNames = {"payout_no"}),
        indexes = {
                @Index(name = "idx_payout_merchant", columnList = "merchant_no, period_end"),
                @Index(name = "idx_payout_status", columnList = "status")
        })
@Getter
@Setter
@NoArgsConstructor
public class SettlementPayout {

    public static final String CALCULATED = "CALCULATED";
    public static final String SUBMITTED = "SUBMITTED";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String RETURNED = "RETURNED";

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "payout_no", nullable = false, length = 40)
    private String payoutNo;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    /** 收款结算账户；未绑定时落占位，出款前必须补 */
    @Column(nullable = false, length = 40)
    private String settleAccountNo;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private LocalDate periodStart;

    @Column(nullable = false)
    private LocalDate periodEnd;

    @Column(nullable = false)
    private int itemCount;

    @Column(nullable = false)
    private long grossMinor;

    @Column(nullable = false)
    private long refundMinor;

    @Column(nullable = false)
    private long chargebackMinor;

    @Column(nullable = false)
    private long feeMinor;

    @Column(nullable = false)
    private long fxCostMinor;

    @Column(nullable = false)
    private long adjustMinor;

    @Column(nullable = false)
    private long netMinor;

    @Column(nullable = false, length = 16)
    private String status = CALCULATED;

    private LocalDateTime submittedAt;

    private LocalDateTime completedAt;

    @Column(length = 40)
    private String bankReceiptNo;

    /** 失败或退票原因，页面直接展示，不再去翻日志 */
    @Column(length = 300)
    private String failReason;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
