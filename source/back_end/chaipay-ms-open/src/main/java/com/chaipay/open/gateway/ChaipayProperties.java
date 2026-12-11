package com.chaipay.open.gateway;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * chaipay 开放平台参数。商户侧（发起支付的一方）用 appPrivateKey 签名、用 chaipayPublicKey 验签；
 * 网关侧（扮演 chaipay 平台）用 platformPrivateKey 签名、用 appPublicKey 验签。
 *
 * <p>真实接入时这四把钥匙分别在不同机器上；本项目把两侧放在同一个进程里模拟，
 * 但签名和验签走的是货真价实的 SHA256withRSA，不是开关判断。
 */
@Data
@ConfigurationProperties(prefix = "chaipay")
public class ChaipayProperties {

    /** 商户应用 ID，形如 2021000000000001 */
    private String appId;

    /** 网关地址（含 /openapi/chaipay 前缀） */
    private String gatewayUrl = "http://localhost:8099/openapi/chaipay";

    /** 异步通知地址：chaipay 网关回调商户 */
    private String notifyUrl = "http://localhost:8099/api/chaipay/notify";

    /** 收银台页面地址（模拟买家扫码后看到的页面） */
    private String cashierUrl = "http://localhost:8099/openapi/chaipay/cashier";

    private boolean enabled = true;

    /** 商户应用私钥（PKCS8，Base64） */
    private String appPrivateKey;

    /** chaipay 平台公钥（X509，Base64），商户侧验签用 */
    private String chaipayPublicKey;

    /** 平台私钥（PKCS8，Base64），仅网关模拟侧使用 */
    private String platformPrivateKey;

    /** 商户应用公钥（X509，Base64），仅网关模拟侧验签用 */
    private String appPublicKey;

    /** 通知重试次数上限 */
    private int notifyMaxRetry = 3;

    /** 支付账户：充值单有效期（分钟），超时自动关单 */
    private int rechargeExpireMinutes = 30;

    /** 提现到账天数，真实业务 T+1，演示环境可调成 0 便于当天走完 */
    private int withdrawArriveDays = 1;

    /** 提现手续费率（万分之几），默认 5 表示 0.05% */
    private int withdrawFeeBps = 5;

    /** 提现手续费下限（分），默认 2 分，避免 1 元提现也走一趟银行 */
    private long withdrawFeeMinMinor = 2;

    /** 单笔限额默认值（分），开户未指定时用 */
    private long defaultSingleLimitMinor = 500_000;

    /** 日累计限额默认值（分） */
    private long defaultDailyLimitMinor = 2_000_000;
}
