package com.chaipay.open.support;

import com.chaipay.common.exception.BizException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;

/**
 * chaipay 协议的两个地基：待签串拼装 + RSA2 签名验签；以及「元」与「分」的换算。
 *
 * <p>待签串规则照支付宝：参数按 key 升序，去掉 sign 与 sign_type，空值不参与，
 * 用 k=v 以 & 连接。规则本身不难，难在所有入口（下单、查单、关单、退款、通知）
 * 必须用同一套拼法，差一个字段验签就过不去 —— 这也是排查线上签名问题先看「拼串」的原因。
 */
public final class ChaipaySign {

    private static final String ALGORITHM = "SHA256withRSA";

    private ChaipaySign() {
    }

    /**
     * 拼接待签名字符串：按 key 升序、跳过空值与 sign 字段。
     */
    public static String canonical(Map<String, String> params) {
        Map<String, String> sorted = new TreeMap<>(params);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            String key = e.getKey();
            String value = e.getValue();
            if ("sign".equals(key) || "sign_type".equals(key) || value == null || value.isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(key).append('=').append(value);
        }
        return sb.toString();
    }

    /**
     * 用商户私钥对参数做国密 SM2 签名。
     */
    public static String sign(Map<String, String> params, String privateKeyBase64) {
        try {
            Signature signer = Signature.getInstance(ALGORITHM);
            signer.initSign(privateKey(privateKeyBase64));
            signer.update(canonical(params).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (Exception e) {
            throw new BizException("chaipay 签名失败：" + e.getMessage());
        }
    }

    /**
     * 用商户公钥验签，失败返回 false。
     */
    public static boolean verify(Map<String, String> params, String publicKeyBase64) {
        String sign = params.get("sign");
        if (sign == null || sign.isBlank()) {
            return false;
        }
        try {
            Signature verifier = Signature.getInstance(ALGORITHM);
            verifier.initVerify(publicKey(publicKeyBase64));
            verifier.update(canonical(params).getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(sign));
        } catch (Exception e) {
            return false;
        }
    }

    private static PrivateKey privateKey(String base64) throws Exception {
        byte[] der = Base64.getDecoder().decode(base64.replaceAll("\\s+", ""));
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static PublicKey publicKey(String base64) throws Exception {
        byte[] der = Base64.getDecoder().decode(base64.replaceAll("\\s+", ""));
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    /**
     * 交易币种小数位。协议里的 total_amount 是「元」字符串（两位小数），
     * 库里一律存最小单位整数，换算只在这一个地方做。
     */
    public static int decimals(String currency) {
        return switch (currency == null ? "" : currency.toUpperCase()) {
            case "JPY", "KRW", "IDR", "VND" -> 0;
            case "KWD", "BHD", "JOD" -> 3;
            default -> 2;
        };
    }

    /**
     * 最小单位转主单位字符串，按币种精度补齐。
     */
    public static String toMajor(long amountMinor, String currency) {
        return BigDecimal.valueOf(amountMinor)
                .movePointLeft(decimals(currency))
                .setScale(decimals(currency), RoundingMode.UNNECESSARY)
                .toPlainString();
    }

    /**
     * 主单位字符串转最小单位。
     */
    public static long toMinor(String major, String currency) {
        return new BigDecimal(major)
                .movePointRight(decimals(currency))
                .setScale(0, RoundingMode.UNNECESSARY)
                .longValueExact();
    }
}
