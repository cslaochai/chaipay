package com.chaipay.open.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** 冻结入参：解冻传同样的 bizNo */
public record AccountFreezeDTO(
        @NotBlank(message = "请输入账户号") String accountNo,
        @Min(value = 1, message = "冻结金额必须大于 0") long amountMinor,
        @NotBlank(message = "业务单号不能为空") String bizNo,
        String remark) {
}
