package com.chaipay.refund.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * 代客退款申请入参。
 *
 * <p>退款不是平台替商户做主，是替商户干活：金额、原因、依据（客服工单号）三样都得有，
 * 缺一样就不该出账。
 *
 * @param intentNo    原交易号
 * @param amountMinor 退款金额，交易币种最小单位
 * @param reason      退款原因
 * @param ticketNo    关联的客服工单号
 */
public record RefundApplyDTO(
        @NotBlank(message = "原交易号不能为空") String intentNo,
        @Min(value = 1, message = "退款金额必须大于 0") long amountMinor,
        @NotBlank(message = "退款原因不能为空") String reason,
        @NotBlank(message = "代客退款必须关联客服工单号") String ticketNo) {
}
