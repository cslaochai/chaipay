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
import java.time.LocalDateTime;

/**
 * 锁汇报价单。跨境收款必须先把「客户价」锁住，否则结算时汇率波动会直接变成损益。
 */
@TableName("fx_quote")
@Getter
@Setter
@NoArgsConstructor
public class FxQuote {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 报价单号，形如 FXQ20261210103012345。 */
    @TableField("quote_no")
    private String quoteNo;

    /** 锁汇的商户号。 */
    private String merchantNo;

    /** 基准币种：商户卖出的一方。 */
    private String baseCurrency;

    /** 报价币种：商户买入的一方，通常等于结算币种。 */
    private String quoteCurrency;

    /** 银行间中间价，平台以此价向流动性提供商平盘 */
    private BigDecimal midRate;

    /** 给商户的成交价，含平台点差 */
    private BigDecimal clientRate;

    /** 平台点差，万分比；35 表示 0.35%。 */
    private int spreadBps;

    /** 报价单状态：ACTIVE / USED / EXPIRED。 */
    private Enums.FxQuoteStatus status = Enums.FxQuoteStatus.ACTIVE;

    /** 锁汇到期时间，过期后不可再用。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expiresAt;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
