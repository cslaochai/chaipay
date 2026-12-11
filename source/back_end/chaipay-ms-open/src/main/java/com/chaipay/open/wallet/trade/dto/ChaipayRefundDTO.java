package com.chaipay.open.wallet.trade.dto;

import jakarta.validation.constraints.Min;
/**
 * 网关退款请求体：交易号、退款单号、退款金额与原因。
 *
 * @param intentNo  平台交易号
 * @param refundNo  商户退款单号，用于幂等
 * @param amountMinor 退款金额，最小货币单位
 * @param reason    退款原因
 */

public record ChaipayRefundDTO(@Min(value = 1, message = "退款金额必须大于 0") long amountMinor, String reason) {
}
