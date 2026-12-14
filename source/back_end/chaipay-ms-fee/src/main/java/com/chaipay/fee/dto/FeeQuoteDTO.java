package com.chaipay.fee.dto;

/**
 * 计费试算入参：给定商户、通道、金额、币种，问「这笔要收多少、成本多少、赚多少」。
 *
 * @param merchantNo    商户号，可空（只看全局规则时）
 * @param channelCode   通道编码，可空
 * @param paymentMethod 支付产品编码，可空
 * @param amountMinor   金额（分）
 * @param currency      币种
 * @param scheme        卡组织，可空
 */
public record FeeQuoteDTO(String merchantNo, String channelCode, String paymentMethod,
                          long amountMinor, String currency, String scheme) {
}