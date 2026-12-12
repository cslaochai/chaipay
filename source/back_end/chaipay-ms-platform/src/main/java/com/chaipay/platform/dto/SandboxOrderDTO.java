package com.chaipay.platform.dto;

/**
 * 调试台跨境下单入参：金额用主单位字符串，跟开放平台协议一致。
 *
 * @param merchantNo     商户号
 * @param outTradeNo     商户订单号，空则自动生成
 * @param amount         交易金额，主单位，如 "128.50"
 * @param currency       交易币种
 * @param settleCurrency 结算币种，与交易币种不同则受理时锁汇
 * @param country        交易发生国家
 * @param cardBin        卡 BIN，可空
 * @param paymentMethod  支付方式，空按 CARD
 * @param autoCapture    是否受理即请款
 * @param autoRetry      首次失败是否换通道重试
 */
public record SandboxOrderDTO(String merchantNo, String outTradeNo, String amount, String currency,
                              String settleCurrency, String country, String cardBin, String paymentMethod,
                              Boolean autoCapture, Boolean autoRetry) {
}