package com.chaipay.channel.chaibank;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * 机机接口签名器：给每个发往银行的请求加四个头。
 *
 * <pre>
 * canonical = method + "\n" + path(含 query) + "\n" + timestamp + "\n" + nonce + "\n" + sha256Hex(body)
 * X-Signature = Base64( ECDSA-SHA256( canonical, 本平台私钥 ) )
 * </pre>
 *
 * <p>银行侧按 partner_key 表登记的公钥验签，时间戳 5 分钟内有效、nonce 一次性。
 * 演示环境不做 CA，私钥明文放配置里；生产应换成 KMS / 加密配置。
 */
public class ChaiBankSigner implements ClientHttpRequestInterceptor {

    private final String partnerId;
    private final PrivateKey privateKey;

    public ChaiBankSigner(ChaiBankProperties properties) {
        this.partnerId = properties.partnerId();
        this.privateKey = loadKey(properties.signPrivateKey());
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String path = request.getURI().getRawPath()
                + (request.getURI().getRawQuery() == null ? "" : "?" + request.getURI().getRawQuery());
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String nonce = UUID.randomUUID().toString().replace("-", "");
        String canonical = request.getMethod().name() + "\n" + path + "\n" + timestamp + "\n" + nonce
                + "\n" + sha256Hex(body);
        request.getHeaders().set("X-Partner-Id", partnerId);
        request.getHeaders().set("X-Timestamp", timestamp);
        request.getHeaders().set("X-Nonce", nonce);
        request.getHeaders().set("X-Signature", sign(canonical));
        return execution.execute(request, body);
    }

    /** 签名，任何异常都抛出，不能默默发一个没签名的请求出去。 */
    private String sign(String canonical) {
        try {
            Signature signer = Signature.getInstance("SHA256withECDSA");
            signer.initSign(privateKey);
            signer.update(canonical.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (Exception e) {
            throw new IllegalStateException("银行接口签名失败：" + e.getMessage(), e);
        }
    }

    private static PrivateKey loadKey(String base64) {
        try {
            byte[] der = Base64.getDecoder().decode(base64);
            return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException("银行接口私钥加载失败：" + e.getMessage(), e);
        }
    }

    private static String sha256Hex(byte[] body) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(body == null ? new byte[0] : body);
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}