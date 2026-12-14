package com.chaipay.channel.csbank;

/**
 * CS Bank 报文：只保留适配层真正用到的字段，与银行侧 DTO 解耦。
 */
public final class CsBankDtos {

    private CsBankDtos() {
    }

    /**
     * 银行账户。
     *
     * @param accountNo      账号
     * @param accountName    户名
     * @param accountType    账户类型
     * @param currency       币种
     * @param balanceMinor   账面余额（分）
     * @param availableMinor 可用余额（分）
     * @param status         状态
     */
    public record BankAccount(String accountNo, String accountName, String accountType, String currency,
                              long balanceMinor, long availableMinor, String status) {
    }

    /**
     * 出款单。
     *
     * @param payoutNo   出款指令号
     * @param status     ACCEPTED / PROCESSING / SUCCESS / RETURNED
     * @param receiptNo  银行回执号
     * @param failCode   退汇码
     * @param failReason 退汇原因
     */
    public record BankPayout(String payoutNo, String status, String receiptNo, String failCode, String failReason) {
    }

    /**
     * 授权应答。
     *
     * @param authNo       银行授权流水号
     * @param result       APPROVED / DECLINED / THREE_DS
     * @param responseCode 应答码
     * @param responseMsg  应答说明
     * @param threeDs      是否需要 3DS 挑战
     */
    public record BankAuth(String authNo, String result, String responseCode, String responseMsg, boolean threeDs) {
    }

    /**
     * 入账指令。
     *
     * @param accountNo        入账账号
     * @param amountMinor      金额（分）
     * @param currency         币种
     * @param refNo            关联业务号，幂等键
     * @param bizType          业务类型
     * @param counterpartyName 对方户名
     * @param remark           摘要
     */
    public record CreditCommand(String accountNo, long amountMinor, String currency, String refNo,
                                String bizType, String counterpartyName, String remark) {
    }

    /**
     * 出款指令。
     *
     * @param payoutNo       指令号，银行按它幂等
     * @param payerAccountNo 付款账号
     * @param payeeName      收款户名
     * @param payeeAccountNo 收款账号
     * @param payeeBank      收款开户行
     * @param amountMinor    金额（分）
     * @param currency       币种
     * @param remark         附言
     */
    public record PayoutCommand(String payoutNo, String payerAccountNo, String payeeName, String payeeAccountNo,
                                String payeeBank, long amountMinor, String currency, String remark) {
    }

    /**
     * 卡授权请求。
     *
     * @param requestId    收单方流水号，幂等键
     * @param cardNo       卡号
     * @param amountMinor  金额（分）
     * @param currency     币种
     * @param merchantName 商户名称
     * @param mcc          商户类别码
     * @param channel      受理渠道 ECOM / POS
     */
    public record CardAuthCommand(String requestId, String cardNo, long amountMinor, String currency,
                                  String merchantName, String mcc, String channel) {
    }
}