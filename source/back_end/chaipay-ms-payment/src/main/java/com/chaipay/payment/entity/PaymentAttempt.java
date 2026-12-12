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
 * 单次渠道尝试。一次 intent 可以有 N 条 attempt：
 * 第 1 条超时（unknown）、第 2 条被拒、第 3 条成功，商户看到的仍是同一个 intentNo。
 */
@TableName("payment_attempt")
@Getter
@Setter
@NoArgsConstructor
public class PaymentAttempt {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("attempt_no")
    private String attemptNo;

    private String intentNo;

    /** 本次尝试走的通道编码。 */
    private String channelCode;

    private String channelName;

    private Enums.AttemptStatus status;

    /** 渠道侧流水号，对账的匹配键 */
    private String channelRef;

    private String declineCode;

    private String message;

    private long amountMinor;

    private String currency;

    /** 本次尝试的结算金额。 */
    private long settleAmountMinor;

    private long feeMinor;

    private long channelCostMinor;

    private long platformFeeMinor;

    /** 渠道响应耗时，毫秒；排障与 SLA 统计用。 */
    private int latencyMs;

    /** 路由得分，用于解释「为什么选它」。 */
    private double routeScore;

    private String routeReason;

    /** 是否已进入结算批次，防止重复结算。 */
    private boolean settled;

    private String settlementBatchNo;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishedAt;
}
