package com.chaipay.open.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** 直接扣款入参 */
public record AccountDebitDTO(
        @NotBlank(message = "请输入账户号") String accountNo,
        @Min(value = 1, message = "扣款金额必须大于 0") long amountMinor,
        @NotBlank(message = "业务单号不能为空") String bizNo,
        String remark) {
}
