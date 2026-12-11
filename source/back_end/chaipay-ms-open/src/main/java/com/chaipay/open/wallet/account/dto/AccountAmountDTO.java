package com.chaipay.open.wallet.account.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** 账户冻/解/扣的通用入参：金额单位是分，bizNo 由调用方保证幂等 */
public record AccountAmountDTO(
        @Min(value = 1, message = "金额必须大于 0") long amountMinor,
        @NotBlank(message = "业务单号不能为空") String bizNo,
        String remark) {
}
