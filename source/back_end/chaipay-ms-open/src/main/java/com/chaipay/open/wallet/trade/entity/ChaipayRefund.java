package com.chaipay.open.wallet.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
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
@TableName("chaipay_refund")
@Getter
@Setter
@NoArgsConstructor
public class ChaipayRefund {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("trade_no")
    private String tradeNo;

    @TableField("out_trade_no")
    private String outTradeNo;

    @TableField("out_refund_no")
    private String outRefundNo;

    /** 平台退款单号（商户侧落「渠道退费流水号」，与自己的退费单号分开记） */
    @TableField("refund_no")
    private String refundNo;

    @TableField("amount_minor")
    private long amountMinor;

    private String currency;

    private Enums.ChaipayRefundStatus status = Enums.ChaipayRefundStatus.REFUND_SUCCESS;

    private String reason;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
