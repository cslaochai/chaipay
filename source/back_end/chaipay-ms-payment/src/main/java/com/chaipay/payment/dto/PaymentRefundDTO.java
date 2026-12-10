package com.chaipay.payment.dto;

import jakarta.validation.constraints.Min;

/** 支付单退款入参 */
public record PaymentRefundDTO(@Min(value = 1, message = "退款金额必须大于 0") long amountMinor, String reason) {
}
