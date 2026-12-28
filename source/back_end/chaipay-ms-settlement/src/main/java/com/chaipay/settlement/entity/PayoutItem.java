package com.chaipay.settlement.entity;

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
 * 出款明细：商户问「为什么少了两万块」时的唯一答案。
 * TRADE 正数、REFUND/CHARGEBACK/FEE/HOLD 负数、ADJUST 补差，合计等于出款净额。
 * HOLD 把在扣暂扣从笼统的「账本差额」里拆出来，sourceNo 直接是暂扣号，可逐笔追溯。
 */
@TableName("payout_item")
@Getter
@Setter
@NoArgsConstructor
public class PayoutItem {

    public static final String TRADE = "TRADE";
    public static final String REFUND = "REFUND";
    public static final String CHARGEBACK = "CHARGEBACK";
    public static final String FEE = "FEE";
    public static final String ADJUST = "ADJUST";
    public static final String FX = "FX";
    public static final String HOLD = "HOLD";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属打款单号。 */
    private String payoutNo;

    /** 来源类型：结算单或人工调整。 */
    private String sourceType;

    /** 来源单号。 */
    private String sourceNo;

    /** 业务日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate bizDate;

    /** 原始金额，最小货币单位。 */
    private long amountMinor;

    /** 币种。 */
    private String currency;

    /** 折算到打款币种后的金额。 */
    private long amountSettleMinor;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
