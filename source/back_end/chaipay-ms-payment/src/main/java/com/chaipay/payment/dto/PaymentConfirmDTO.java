package com.chaipay.payment.dto;

/** 3DS 结果回填入参：true 表示用户在发卡行侧通过验证 */
public record PaymentConfirmDTO(boolean approve) {
}
