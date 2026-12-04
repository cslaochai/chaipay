package com.corridor.chaipay.account;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 账户相关入参。金额全部是「分」的整数，接口里不出现小数，
 * 免得元/分换算在前后端各写一遍、各错一次。
 */
public final class AccountDtos {

    private AccountDtos() {
    }

    public record Open(
            @NotBlank @Pattern(regexp = "BUYER|MERCHANT|PLATFORM", message = "ownerType 只能是 BUYER/MERCHANT/PLATFORM")
            String ownerType,
            @NotBlank String ownerId,
            @NotBlank String ownerName,
            @Pattern(regexp = "CNY|USD|HKD|EUR", message = "币种只支持 CNY/USD/HKD/EUR") String currency,
            Long singleLimitMinor,
            Long dailyLimitMinor) {
    }

    public record Recharge(
            @NotBlank String accountNo,
            @Min(1) long amountMinor,
            @Pattern(regexp = "BANK_SIM|CARD_SIM|ADMIN", message = "渠道不支持") String channel) {
    }

    /** 支付平台/银行回调：channelTxnNo 必填，用来核对「这笔钱确实是这个渠道打进来的」 */
    public record RechargeConfirm(@NotBlank String channelTxnNo) {
    }

    public record Withdraw(
            @NotBlank String accountNo,
            @Min(1) long amountMinor,
            @NotBlank String bankCardNo) {
    }

    public record Freeze(
            @NotBlank String accountNo,
            @Min(1) long amountMinor,
            @NotBlank String bizNo,
            String remark) {
    }

    public record WalletPay(
            @NotBlank String accountNo,
            @NotBlank String outTradeNo,
            @Min(1) long amountMinor,
            String subject) {
    }

    public record Debit(
            @NotBlank String accountNo,
            @Min(1) long amountMinor,
            @NotBlank String bizNo,
            String remark) {
    }
}
