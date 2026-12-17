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
 * @param keyId          本平台密钥标识，随 X-Key-Id 发出，银行按它选公钥
 * @param clientCertPem  本平台客户端证书（PEM），银行走证书链校验时必须配
 * @param clientKeystore 本平台客户端密钥库路径（PKCS12，含私钥与证书），配了优先于裸私钥
 * @param clientKeystorePassword 密钥库口令
 * @param clientKeystoreType     密钥库类型，默认 PKCS12
 * @param clientKeystoreAlias    取哪个条目，空则取第一把带私钥的
 * @param signPrivateKey 合作方私钥（PKCS8 的 Base64），空则不发签名
 * @param bankPublicKey  银行签名公钥（X.509 的 Base64），配了就验响应
 * @param bankKeyId      银行密钥标识，配了会校验响应头里的 Key-Id
 */
@ConfigurationProperties(prefix = "chaibank")
public record ChaiBankProperties(boolean enabled, String baseUrl, String settleAccount,
                               String payoutBank, int connectTimeout, int readTimeout,
                               String partnerId, String keyId, String clientCertPem,
                               String clientKeystore, String clientKeystorePassword,
                               String clientKeystoreType, String clientKeystoreAlias,
                               String signPrivateKey,
                               String bankPublicKey, String bankKeyId) {

    public ChaiBankProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "http://localhost:8096" : baseUrl;
        settleAccount = settleAccount == null || settleAccount.isBlank() ? "6217000000000001" : settleAccount;
        payoutBank = payoutBank == null || payoutBank.isBlank() ? "ChaiBank" : payoutBank;
        connectTimeout = connectTimeout <= 0 ? 2000 : connectTimeout;
        readTimeout = readTimeout <= 0 ? 5000 : readTimeout;
        partnerId = partnerId == null || partnerId.isBlank() ? "CHAIPAY" : partnerId;
        keyId = keyId == null || keyId.isBlank() ? "K1" : keyId;
    }

    /** 是否配了私钥或密钥库，配了就对机机接口签名。 */
    public boolean signed() {
        return (signPrivateKey != null && !signPrivateKey.isBlank())
                || (clientKeystore != null && !clientKeystore.isBlank());
    }

    /** 是否配了银行公钥，配了就校验银行响应的签名。 */
    public boolean verifiesResponse() {
        return bankPublicKey != null && !bankPublicKey.isBlank();
    }
}