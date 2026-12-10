package com.chaipay.fx.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 锁汇报价入参。
 *
 * @param merchantNo     商户号
 * @param baseCurrency   基准币种，商户卖出方，3 位大写
 * @param quoteCurrency  报价币种，商户买入方，3 位大写
 */
public record FxQuoteDTO(
        @NotBlank(message = "请输入商户号") String merchantNo,
        @NotBlank(message = "请输入基准币种")
        @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String baseCurrency,
        @NotBlank(message = "请输入报价币种")
        @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String quoteCurrency) {
}