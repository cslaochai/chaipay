package com.chaipay.merchant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;

/**
 * 商户进件入参。费率一律用万分比，避免前端出现 0.006 这类小数。
 *
 * @param name               商户名称
 * @param country            注册地，ISO-3166 alpha-2
 * @param settlementCurrency 结算币种，ISO-4217
 * @param mcc                行业类别码，4 位数字，可空
 * @param feeRateBps         手续费万分比，250 表示 2.50%
 * @param fixedFeeMinor      每笔固定手续费，结算币种最小单位
 * @param riskLevel          风控等级，可空，默认 NORMAL
 */
public record MerchantCreateDTO(
        @NotBlank(message = "请输入商户名称") String name,
        @NotBlank(message = "请输入国家或地区代码") String country,
        @NotBlank(message = "请输入结算币种") String settlementCurrency,
        @Pattern(regexp = "^$|^\\d{4}$", message = "行业类别码 MCC 需为 4 位数字") String mcc,
        @Min(value = 0, message = "费率不能小于 0")
        @Max(value = 10000, message = "费率不能超过 10000 bps（100%）") int feeRateBps,
        @Min(value = 0, message = "固定手续费不能小于 0") long fixedFeeMinor,
        String riskLevel) {
}