package com.chaipay.merchant.vo;

/**
 * 商户下拉选项：只带展示需要的最小字段，万级商户下按关键字远程检索。
 *
 * @param merchantNo         商户号
 * @param name               商户名称
 * @param country            注册地
 * @param settlementCurrency 结算币种
 */
public record MerchantOptionVO(String merchantNo, String name, String country, String settlementCurrency) {
}