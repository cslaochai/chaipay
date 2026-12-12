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

import java.time.LocalDateTime;

/**
 * 退款单。退款不是「点一下就完事」，而是一张带金额、手续费冲回、渠道回执的单据，
 * 后续争议举证和账务核对都以它为准。
 */
@TableName("refund")
@Getter
@Setter
@NoArgsConstructor
public class Refund {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 退款单号，形如 RFN20261210103012345。 */
    @TableField("refund_no")
    private String refundNo;

    /** 原支付意图号。 */
    private String intentNo;

    private String merchantNo;

    private long amountMinor;

    private String currency;

    /** 本次退款对应的结算金额（结转前，按比例拆分）。 */
    private long settleAmountMinor;

    /** 本次冲回的手续费。 */
    private long feeMinor;

    private Enums.RefundStatus status;

    private String reason;

    private String channelRef;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
