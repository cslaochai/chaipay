package com.chaipay.settlement.entity;

import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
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

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 打款单号。 */
    @Column(name = "payout_no", nullable = false, length = 40)
    private String payoutNo;

    /** 商户号。 */
    @Column(nullable = false, length = 40)
    private String merchantNo;

    /** 收款结算账户；未绑定时落占位，出款前必须补 */
    @Column(nullable = false, length = 40)
    private String settleAccountNo;

    /** 打款币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 结算期间起。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodStart;

    /** 结算期间止。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodEnd;

    /** 明细笔数。 */
    @Column(nullable = false)
    private int itemCount;

    /** 期间交易总额。 */
    @Column(nullable = false)
    private long grossMinor;

    /** 期间退款额。 */
    @Column(nullable = false)
    private long refundMinor;

    /** 期间拒付额。 */
    @Column(nullable = false)
    private long chargebackMinor;

    /** 期间手续费。 */
    @Column(nullable = false)
    private long feeMinor;

    /** 汇兑成本。 */
    @Column(nullable = false)
    private long fxCostMinor;

    /** 人工调整额，可正可负。 */
    @Column(nullable = false)
    private long adjustMinor;

    /** 应付净额，等于账本可打款余额。 */
    @Column(nullable = false)
    private long netMinor;

    /** 状态：已计算 / 已提交 / 已完成 / 失败 / 退票。 */
    @Column(nullable = false, length = 16)
    private String status = CALCULATED;

    /** 提交银行时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submittedAt;

    /** 完成时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime completedAt;

    /** 银行回执号。 */
    @Column(length = 40)
    private String bankReceiptNo;

    /** 失败或退票原因，页面直接展示，不再去翻日志 */
    @Column(length = 300)
    private String failReason;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
