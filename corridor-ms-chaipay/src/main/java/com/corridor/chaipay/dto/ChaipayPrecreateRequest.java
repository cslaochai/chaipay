package com.corridor.chaipay.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * 预下单入参。金额是最小单位整数；金额的「元」字符串只在网关协议那一层出现。
 */
public record ChaipayPrecreateRequest(
        @NotBlank String merchantNo,
        @NotBlank String orderNo,
        @Min(1) long amountMinor,
        @NotBlank String currency,
        String country,
        String subject) {
}
