package com.chaipay.fx.entity;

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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 锁汇报价单。跨境收款必须先把「客户价」锁住，否则结算时汇率波动会直接变成损益。
 */
@Entity
@Table(name = "fx_quote",
        uniqueConstraints = @UniqueConstraint(columnNames = {"quote_no"}),
        indexes = @Index(name = "idx_fx_merchant", columnList = "merchant_no"))
@Getter
@Setter
@NoArgsConstructor
public class FxQuote {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 报价单号，形如 FXQ20261210103012345。 */
    @Column(name = "quote_no", nullable = false, length = 40)
    private String quoteNo;

    /** 锁汇的商户号。 */
    @Column(nullable = false, length = 40)
    private String merchantNo;

    /** 基准币种：商户卖出的一方。 */
    @Column(nullable = false, length = 3)
    private String baseCurrency;

    /** 报价币种：商户买入的一方，通常等于结算币种。 */
    @Column(nullable = false, length = 3)
    private String quoteCurrency;

    /** 银行间中间价，平台以此价向流动性提供商平盘 */
    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal midRate;

    /** 给商户的成交价，含平台点差 */
    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal clientRate;

    /** 平台点差，万分比；35 表示 0.35%。 */
    @Column(nullable = false)
    private int spreadBps;

    /** 报价单状态：ACTIVE / USED / EXPIRED。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Enums.FxQuoteStatus status = Enums.FxQuoteStatus.ACTIVE;

    /** 锁汇到期时间，过期后不可再用。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expiresAt;

    /** 创建时间。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}