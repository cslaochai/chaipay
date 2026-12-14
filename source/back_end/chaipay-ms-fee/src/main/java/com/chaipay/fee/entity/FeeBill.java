package com.chaipay.fee.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 商户费用账单：一个商户一个周期一张，回答「这笔钱怎么少下来的」。
 *
 * <p>净额 = 交易额 - 退款 - 拒付 - 费用 + 调账。四项各自可查来源，
 * 不是拿一个总数糊给商户。
 */
@TableName("fee_bill")
@Getter
@Setter
@NoArgsConstructor
public class FeeBill {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 账单号。 */
    private String billNo;

    /** 商户号。 */
    private String merchantNo;

    /** 周期起。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodStart;

    /** 周期止。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodEnd;

    /** 账单币种。 */
    private String currency;

    /** 交易笔数。 */
    private int bizCount;

    /** 交易总额（分）。 */
    private long grossMinor;

    /** 退款额（分）。 */
    private long refundMinor;

    /** 拒付额（分）。 */
    private long chargebackMinor;

    /** 费用合计（分）。 */
    private long feeMinor;

    /** 换汇成本（分）。 */
    private long fxCostMinor;

    /** 调账（分，可负）。 */
    private long adjustMinor;

    /** 净额（分）= 交易额 - 退款 - 拒付 - 费用 - 换汇成本 + 调账。 */
    private long netMinor;

    /** 状态：GENERATED 已生成 / CONFIRMED 商户已确认。 */
    private String status = "GENERATED";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}