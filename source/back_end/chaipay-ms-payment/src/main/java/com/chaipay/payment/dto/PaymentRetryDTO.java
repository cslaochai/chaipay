package com.chaipay.payment.dto;

/** 重试入参：strategy 为空时按当前默认路由策略重选通道 */
public record PaymentRetryDTO(String strategy) {
}
