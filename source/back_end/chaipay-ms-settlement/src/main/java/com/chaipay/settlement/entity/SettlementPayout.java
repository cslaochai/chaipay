package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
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
@TableName("settlement_payout")
@Getter
@Setter
@NoArgsConstructor
public class SettlementPayout {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 打款单号。 */
    @TableField("payout_no")
    private String payoutNo;

    /** 商户号。 */
    private String merchantNo;

    /** 收款结算账户；未绑定时落占位，出款前必须补 */
    private String settleAccountNo;

    /** 打款币种。 */
    private String currency;

    /** 结算期间起。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodStart;

    /** 结算期间止。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodEnd;

    /** 明细笔数。 */
    private int itemCount;

    /** 期间交易总额。 */
    private long grossMinor;

    /** 期间退款额。 */
    private long refundMinor;

    /** 期间拒付额。 */
    private long chargebackMinor;

    /** 期间手续费。 */
    private long feeMinor;

    /** 汇兑成本。 */
    private long fxCostMinor;

    /** 人工调整额，可正可负。 */
    private long adjustMinor;

    /** 应付净额，等于账本可打款余额。 */
    private long netMinor;

    /** 状态：已计算 / 已提交 / 已完成 / 失败 / 退票。 */
    private Enums.PayoutStatus status = Enums.PayoutStatus.CALCULATED;

    /** 提交银行时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submittedAt;

    /** 完成时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime completedAt;

    /** 银行回执号。 */
    private String bankReceiptNo;

    /** 失败或退票原因，页面直接展示，不再去翻日志 */
    private String failReason;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
