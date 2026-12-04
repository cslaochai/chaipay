package com.corridor.fx;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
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

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "quote_no", nullable = false, length = 40)
    private String quoteNo;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    @Column(nullable = false, length = 3)
    private String baseCurrency;

    @Column(nullable = false, length = 3)
    private String quoteCurrency;

    /** 银行间中间价，平台以此价向流动性提供商平盘 */
    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal midRate;

    /** 给商户的成交价，含平台点差 */
    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal clientRate;

    @Column(nullable = false)
    private int spreadBps;

    @Column(nullable = false, length = 10)
    private String status = "ACTIVE";

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
