package com.chaipay.fx.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 换汇成交单：把一张锁汇报价变成一笔确定的买卖。
 *
 * <p>报价只锁价格，成交才产生义务。成交日（deal_date）确定汇率与金额，
 * 起息日（value_date）才是资金实际划付的日子，两个日期之间就是交割窗口。
 */
@TableName("fx_deal")
@Getter
@Setter
@NoArgsConstructor
public class FxDeal {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 成交号，形如 FXD20261212103012345。 */
    @TableField("deal_no")
    private String dealNo;

    /** 成交类型：SETTLE 结汇 / SALE 售汇 / BUY 买入 / SELL 卖出。 */
    @TableField("deal_type")
    private Enums.FxDealType dealType;

    /** 卖出币种。 */
    @TableField("base_currency")
    private String baseCurrency;

    /** 买入币种。 */
    @TableField("quote_currency")
    private String quoteCurrency;

    /** 卖出金额，最小单位。 */
    @TableField("amount_minor")
    private long amountMinor;

    /** 成交汇率，取报价单的客户价。 */
    private BigDecimal rate;

    /** 买入金额，最小单位，按客户价换算。 */
    @TableField("converted_minor")
    private long convertedMinor;

    /** 关联的锁汇报价号。 */
    @TableField("quote_no")
    private String quoteNo;

    /** 银行成交流水号，真实对接外汇交易平台时回填。 */
    @TableField("bank_ref")
    private String bankRef;

    /** 成交日。 */
    @TableField("deal_date")
    private LocalDate dealDate;

    /** 起息日，即交割日。 */
    @TableField("value_date")
    private LocalDate valueDate;

    /** 状态：PENDING 已成交未交割 / SUCCESS 已交割 / FAILED / REVERSED。 */
    private Enums.FxDealStatus status = Enums.FxDealStatus.PENDING;

    /** 交割生成的记账批次号。 */
    @TableField("voucher_no")
    private String voucherNo;

    /** 创建时间。 */
    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}