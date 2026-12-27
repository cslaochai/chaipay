package com.chaipay.refund.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 退款台账的一行：两张来源的退款单按统一口径摊平后的样子。
 *
 * <p>平台代客退款有手续费冲回、结算金额、客服工单、操作人；
 * 商户自主退款只有「退了多少、为什么退、谁的单」，这些列为 0 或空。
 * 来源靠 {@code source} 区分，不靠字段有没有值去猜。
 */
@Getter
@Setter
@NoArgsConstructor
public class RefundLedgerRow {

    /** 退款单号 */
    private String refundNo;

    /** 来源：PLATFORM 平台代客 / MERCHANT 商户自主 */
    private String source;

    /** 原交易单号 */
    private String intentNo;

    /** 商户号 */
    private String merchantNo;

    /** 退款金额（最小单位） */
    private Long amountMinor;

    private String currency;

    /** 本次退款结转的结算金额，仅平台代客退款有 */
    private Long settleAmountMinor;

    /** 本次冲回的手续费，仅平台代客退款有 */
    private Long feeMinor;

    /** 客服工单号，仅平台代客退款有 */
    private String ticketNo;

    /** 操作人，仅平台代客退款有 */
    private String operator;

    /** 归一化状态：SUCCEEDED / CREATED（待复核）/ FAILED */
    private String status;

    private String reason;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt;
}
