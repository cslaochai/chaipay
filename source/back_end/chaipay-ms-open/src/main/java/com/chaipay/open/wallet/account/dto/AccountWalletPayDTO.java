package com.chaipay.open.wallet.account.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** 余额支付入参：outTradeNo 是商户侧订单号，用于防重复扣款 */
public record AccountWalletPayDTO(
        @NotBlank(message = "请输入账户号") String accountNo,
        @NotBlank(message = "商户订单号不能为空") String outTradeNo,
        @Min(value = 1, message = "支付金额必须大于 0") long amountMinor,
        String subject) {
}
