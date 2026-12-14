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
 * @param channelCode    指定通道，如 CHAIBANK_CN；空则按策略路由
 * @param cardNo         卡号，填了才走真实发卡行授权
 * @param expiry         有效期 MMYY
 * @param ecom           是否电商（无卡）交易
 */
public record SandboxOrderDTO(String merchantNo, String outTradeNo, String amount, String currency,
                              String settleCurrency, String country, String cardBin, String paymentMethod,
                              Boolean autoCapture, Boolean autoRetry,
                              String channelCode, String cardNo, String expiry, Boolean ecom) {
}