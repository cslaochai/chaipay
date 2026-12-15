package com.chaipay.payment.entity;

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
 * 支付意图 = 商户的一笔收款诉求。重试只新增 attempt，intentNo 对商户恒定不变。
 */
@TableName("payment_intent")
@Getter
@Setter
@NoArgsConstructor
public class PaymentIntent {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("intent_no")
    private String intentNo;

    private String merchantNo;

    private String merchantName;

    /** 商户订单号，幂等校验的一部分 */
    private String orderNo;

    /** 交易金额，交易币种最小单位。 */
    private long amountMinor;

    /** 交易币种，ISO 4217。 */
    private String currency;

    private String settleCurrency;

    /** 结算金额在捕获时锁定，避免汇率漂移影响账务 */
    private long settleAmountMinor;

    /** 商户手续费：按结算金额计，含固定费。 */
    private long feeMinor;

    /** 渠道成本，按通道成本价计。 */
    private long channelCostMinor;

    /** 平台毛利 = 手续费 - 渠道成本，负毛利时置 0。 */
    private long platformFeeMinor;

    private String fxQuoteNo;

    private BigDecimal fxRate;

    private Enums.PaymentStatus status = Enums.PaymentStatus.CREATED;

    /** AUTO：授权成功即请款；MANUAL：等商户显式 capture */
    private String captureMode = "AUTO";

    private String country;

    private String paymentMethod;

    private String cardBin;

    private Enums.RiskDecision riskDecision;

    private String riskReason;

    /** 风控决策完成时间：链路时间轴按它给风控段定位，不拿建单时间凑 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime riskAt;

    /** 实际成交通道编码。 */
    private String channelCode;

    /** 已退款金额，用于判断全额退款还是部分退款。 */
    private long refundedAmountMinor;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime capturedAt;

    private String failReason;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 最后更新时间，异常池按它判断「卡了多久」。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();
}
