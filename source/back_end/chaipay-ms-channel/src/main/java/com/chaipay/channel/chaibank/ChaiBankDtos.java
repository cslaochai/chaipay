package com.chaipay.channel.chaibank;

/**
 * ChaiBank 报文：只保留适配层真正用到的字段，与银行侧 DTO 解耦。
 */
public final class ChaiBankDtos {

    private ChaiBankDtos() {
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
     * @param orgNo          所属法人
     */
    public record BankAccount(String accountNo, String accountName, String accountType, String currency,
                              long balanceMinor, long availableMinor, String status, String orgNo) {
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

    /**
     * 银行法人。
     *
     * @param orgNo   法人号
     * @param orgName 法人名称
     * @param region  DOMESTIC / OVERSEAS
     * @param bic     BIC
     */
    public record BankOrg(String orgNo, String orgName, String region, String bic) {
    }

    /**
     * 银行对账文件登记。
     *
     * @param fileNo      文件号
     * @param orgNo       法人号
     * @param bizDate     业务日期
     * @param fileName    文件名
     * @param lineCount   明细笔数
     * @param creditMinor 贷记合计（分）
     * @param debitMinor  借记合计（分）
     * @param checksum    校验值
     * @param status      状态
     */
    public record BankReconFile(String fileNo, String orgNo, String bizDate, String fileName, int lineCount,
                                long creditMinor, long debitMinor, String checksum, String status) {
    }

    /**
     * 3DS2 会话。
     *
     * @param transId           3DSServerTransID
     * @param authNo            授权号
     * @param messageVersion    协议版本
     * @param deviceChannel     设备通道
     * @param challengeRequired 是否需要挑战
     * @param challengeResult   挑战结果
     * @param eci               电商指示
     * @param cavv              持卡人认证值
     * @param status            会话状态
     */
    public record ThreeDsSession(String transId, String authNo, String messageVersion, String deviceChannel,
                                 Integer challengeRequired, String challengeResult, String eci, String cavv,
                                 String status) {
    }
}