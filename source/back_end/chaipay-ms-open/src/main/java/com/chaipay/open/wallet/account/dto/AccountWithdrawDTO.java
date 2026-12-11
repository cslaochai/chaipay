package com.chaipay.open.wallet.account.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** 提现申请入参 */
public record AccountWithdrawDTO(
        @NotBlank(message = "请输入账户号") String accountNo,
        @Min(value = 1, message = "提现金额必须大于 0") long amountMinor,
        @NotBlank(message = "请输入银行卡号") String bankCardNo) {
}
