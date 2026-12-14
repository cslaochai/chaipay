package com.chaipay.channel.csbank;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * CS Bank 银行仿真的连接参数。
 *
 * <p>不配也能跑：默认连本机 8096，连不上只记日志，不影响平台自身记账。
 *
 * @param enabled       是否启用真实银行对接
 * @param baseUrl       银行核心地址
 * @param settleAccount 清算入账用的备付金账号
 * @param payoutBank    出款收款行名称
 * @param connectTimeout 连接超时（毫秒）
 * @param readTimeout    读超时（毫秒）
 */
@ConfigurationProperties(prefix = "csbank")
public record CsBankProperties(boolean enabled, String baseUrl, String settleAccount,
                               String payoutBank, int connectTimeout, int readTimeout) {

    public CsBankProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "http://localhost:8096" : baseUrl;
        settleAccount = settleAccount == null || settleAccount.isBlank() ? "6217000000000001" : settleAccount;
        payoutBank = payoutBank == null || payoutBank.isBlank() ? "CS Bank" : payoutBank;
        connectTimeout = connectTimeout <= 0 ? 2000 : connectTimeout;
        readTimeout = readTimeout <= 0 ? 5000 : readTimeout;
    }
}