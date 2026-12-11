package com.chaipay.open.wallet.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 开户入参：限额单位为分，不传表示不限额 */
public record AccountOpenDTO(
        @NotBlank(message = "请选择账户主体类型")
        @Pattern(regexp = "BUYER|MERCHANT|PLATFORM", message = "账户主体类型只能是 BUYER/MERCHANT/PLATFORM")
        String ownerType,
        @NotBlank(message = "主体编号不能为空") String ownerId,
        @NotBlank(message = "请输入主体名称") String ownerName,
        @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String currency,
        Long singleLimitMinor,
        Long dailyLimitMinor) {
}
