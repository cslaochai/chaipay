package com.chaipay.open.wallet.trade.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 预下单入参。金额是最小单位整数；金额的「元」字符串只在网关协议那一层出现。
 */
public record ChaipayPrecreateDTO(
        @NotBlank(message = "请输入商户号") String merchantNo,
        @NotBlank(message = "请输入订单号") String orderNo,
        @Min(value = 1, message = "支付金额必须大于 0") long amountMinor,
        @NotBlank(message = "请选择币种")
        @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String currency,
        String country,
        String subject) {
}
