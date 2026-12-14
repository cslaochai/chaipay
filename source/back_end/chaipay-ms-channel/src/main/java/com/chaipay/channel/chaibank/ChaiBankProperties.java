package com.chaipay.channel.chaibank;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ChaiBank 银行仿真的连接参数。
 *
 * <p>不配也能跑：默认连本机 8096，连不上只记日志，不影响平台自身记账。
 *
 * @param enabled        是否启用真实银行对接
 * @param baseUrl        银行核心地址
 * @param settleAccount  清算入账用的备付金账号
 * @param payoutBank     出款收款行名称
 * @param connectTimeout 连接超时（毫秒）
 * @param readTimeout    读超时（毫秒）
 * @param partnerId      合作方编码，签名头里带
 * @param signPrivateKey 合作方私钥（PKCS8 的 Base64），空则不发签名
 * @param bankPublicKey  银行签名公钥（X.509 的 Base64），配了就验响应
 * @param bankKeyId      银行密钥标识，配了会校验响应头里的 Key-Id
 */
@ConfigurationProperties(prefix = "chaibank")
public record ChaiBankProperties(boolean enabled, String baseUrl, String settleAccount,
                               String payoutBank, int connectTimeout, int readTimeout,
                               String partnerId, String signPrivateKey,
                               String bankPublicKey, String bankKeyId) {

    public ChaiBankProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "http://localhost:8096" : baseUrl;
        settleAccount = settleAccount == null || settleAccount.isBlank() ? "6217000000000001" : settleAccount;
        payoutBank = payoutBank == null || payoutBank.isBlank() ? "ChaiBank" : payoutBank;
        connectTimeout = connectTimeout <= 0 ? 2000 : connectTimeout;
        readTimeout = readTimeout <= 0 ? 5000 : readTimeout;
        partnerId = partnerId == null || partnerId.isBlank() ? "CHAIPAY" : partnerId;
    }

    /** 是否配了私钥，配了就对机机接口签名。 */
    public boolean signed() {
        return signPrivateKey != null && !signPrivateKey.isBlank();
    }

    /** 是否配了银行公钥，配了就校验银行响应的签名。 */
    public boolean verifiesResponse() {
        return bankPublicKey != null && !bankPublicKey.isBlank();
    }
}