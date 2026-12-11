package com.chaipay.open.wallet.trade.entity;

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

import java.time.LocalDateTime;

/**
 * 平台侧退款单。一笔退款一条，out_refund_no 是商户的退费单号。
 *
 * <p>为什么必须单独落一张表：交易表上只有一个「累计已退金额」，
 * 商户网络重试第二次退款请求时，平台只能看到「已退过一次」，看不出这次是不是同一笔。
 * 按 out_refund_no 幂等，商户重试拿回的是上一次的结果，而不是再退一笔钱。
 */
@Entity
@Table(name = "chaipay_refund",
        uniqueConstraints = @UniqueConstraint(name = "uk_cp_out_refund_no", columnNames = {"out_refund_no"}),
        indexes = @Index(name = "idx_cp_refund_trade_no", columnList = "trade_no"))
@Getter
@Setter
@NoArgsConstructor
public class ChaipayRefund {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "trade_no", nullable = false, length = 64)
    private String tradeNo;

    @Column(name = "out_trade_no", nullable = false, length = 64)
    private String outTradeNo;

    @Column(name = "out_refund_no", nullable = false, length = 64)
    private String outRefundNo;

    /** 平台退款单号（商户侧落「渠道退费流水号」，与自己的退费单号分开记） */
    @Column(name = "refund_no", nullable = false, length = 64)
    private String refundNo;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.ChaipayRefundStatus status = Enums.ChaipayRefundStatus.REFUND_SUCCESS;

    @Column(length = 200)
    private String reason;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
