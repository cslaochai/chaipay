package com.corridor.payment.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * 下单请求。amountMinor 是交易币种的最小单位，整数，永远不用浮点。
 */
public record CreatePaymentRequest(
        @NotBlank String merchantNo,
        @NotBlank String orderNo,
        @Min(1) long amountMinor,
        @NotBlank String currency,
        String settleCurrency,
        String fxQuoteNo,
        String country,
        String paymentMethod,
        String cardBin,
        String strategy,
        boolean autoCapture,
        boolean autoRetry) {
}
