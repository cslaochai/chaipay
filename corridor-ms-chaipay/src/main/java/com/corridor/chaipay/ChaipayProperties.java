package com.corridor.chaipay;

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
}
