package com.chaipay.ledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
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
 * 调账单：长款/短款、费用更正、汇兑损益的人工入账依据。
 *
 * <p>调账必须双人：申请人填单，审批人放行，放行后才生成凭证动账。
 * 一个人能自己调账，内控上等于没有内控。
 */
@TableName("adjustment")
@Getter
@Setter
@NoArgsConstructor
public class Adjustment {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 调账单号。 */
    private String adjustNo;

    /** 业务日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate bizDate;

    /** 类型：SHORT 短款 / LONG 长款 / FEE_FIX 费用更正 / FX_DIFF 汇兑损益 / MANUAL 人工调账。 */
    private String adjustType;

    /** 来源单号（差异号、批次号）。 */
    private String refNo;

    /** 涉及商户。 */
    private String merchantNo;

    /** 调账科目。 */
    private String accountNo;

    /** 方向：DEBIT / CREDIT。 */
    private Enums.Direction direction;

    /** 金额（分）。 */
    private long amountMinor;

    /** 币种。 */
    private String currency;

    /** 调账原因，必填。 */
    private String reason;

    /** 状态：PENDING / APPROVED / REJECTED / POSTED。 */
    private String status = "PENDING";

    /** 申请人。 */
    private String applyBy;

    /** 审批人。 */
    private String approveBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime approvedAt;

    /** 生成的凭证号。 */
    private String voucherNo;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}