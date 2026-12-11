package com.chaipay.open.wallet.account.dto;

import jakarta.validation.constraints.NotBlank;

/** 充值到账回调入参：channelTxnNo 用于核对这笔钱确实由该渠道打入 */
public record AccountRechargeConfirmDTO(
        @NotBlank(message = "渠道流水号不能为空") String channelTxnNo) {
}
