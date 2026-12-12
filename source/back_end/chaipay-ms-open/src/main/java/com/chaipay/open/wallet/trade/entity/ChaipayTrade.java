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
 * chaipay 平台侧的交易单。一张码对应一条：out_trade_no 是商户订单号（本项目就是 intentNo），
 * trade_no 是平台生成的交易号，两者一一对应，退款、查单、对账都靠这对键。
 */
@TableName("chaipay_trade")
@Getter
@Setter
@NoArgsConstructor
public class ChaipayTrade {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 应用编号，区分同一商户的不同应用。 */
    @TableField("app_id")
    private String appId;

    /** 商户订单号，商户侧唯一，幂等靠它。 */
    @TableField("out_trade_no")
    private String outTradeNo;

    /** 平台交易号，对外展示与查单用。 */
    @TableField("trade_no")
    private String tradeNo;

    /** 商户号。 */
    private String merchantNo;

    /** 商品标题。 */
    private String subject;

    /** 交易金额，最小单位 */
    private long amountMinor;

    /** 币种。 */
    private String currency;

    /** 交易状态：待支付 / 已支付 / 已关闭 / 已退款（协议原词，对外原样输出）。 */
    private Enums.ChaipayTradeStatus status = Enums.ChaipayTradeStatus.WAIT_BUYER_PAY;

    /** 付款方标识。 */
    @TableField("buyer_id")
    private String buyerId;

    /** 收银台地址，用于扫码或跳转。 */
    @TableField("qr_code")
    private String qrCode;

    /** 异步通知地址，支付成功后回调。 */
    @TableField("notify_url")
    private String notifyUrl;

    /** 已退金额，最小货币单位。 */
    @TableField("refunded_amount_minor")
    private long refundedAmountMinor = 0;

    /**
     * 商户侧是否已把「已付款」落进本地账。网关的 trade_status 只说明买家付了，
     * 不说明商户入账了 —— 这两个状态混用，通知就会在「已付但没入账」时被误判成重复通知。
     */
    @TableField("applied")
    private Boolean applied = Boolean.FALSE;

    /**
     * 是否已入账，已入账的交易才能退款。
     */
    public boolean isApplied() {
        return applied != null && applied;
    }

    /** 支付成功时间。 */
    @TableField("paid_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime paidAt;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @TableField("updated_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();

    /**
     * 是否已支付成功。
     */
    public boolean paid() {
        return status == Enums.ChaipayTradeStatus.TRADE_SUCCESS
                || status == Enums.ChaipayTradeStatus.TRADE_FINISHED;
    }

    /**
     * 剩余可退金额 = 实收 - 已退。
     */
    public long refundableMinor() {
        return amountMinor - refundedAmountMinor;
    }
}
