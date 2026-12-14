package com.chaipay.fee.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 定价快照：下单时把命中的费率钉死在这一笔交易上。
 *
 * <p>没有快照，事后调价就解释不清「这笔为什么收 6 块、那笔为什么收 5 块」，
 * 也没法在商户质疑时还原当时的定价依据。
 */
@TableName("pricing_snapshot")
@Getter
@Setter
@NoArgsConstructor
public class PricingSnapshot {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 快照号。 */
    private String snapshotNo;

    /** 支付意图号。 */
    private String intentNo;

    /** 商户号。 */
    private String merchantNo;

    /** 命中的费率方案号，这里存规则号的组合摘要。 */
    private String planNo;

    /** 卡组织。 */
    private String scheme;

    /** 卡种。 */
    private String cardType;

    /** 区域。 */
    private String region;

    /** 交易金额（分）。 */
    private long grossMinor;

    /** 交易币种。 */
    private String currency;

    /** 向商户收取的费用（分）。 */
    private long merchantFeeMinor;

    /** 我方付给通道/卡组织的成本（分）。 */
    private long platformCostMinor;

    /** 毛利（分）= 商户费 - 成本。 */
    private long revenueMinor;

    /** 定价时参考汇率。 */
    private BigDecimal fxRate;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime pricedAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}