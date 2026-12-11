package com.chaipay.open.wallet.account.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 充值申请入参：金额为分 */
public record AccountRechargeDTO(
        @NotBlank(message = "请输入账户号") String accountNo,
        @Min(value = 1, message = "充值金额必须大于 0") long amountMinor,
        @Pattern(regexp = "BANK_SIM|CARD_SIM|ADMIN", message = "充值渠道只支持 BANK_SIM/CARD_SIM/ADMIN") String channel) {
}
