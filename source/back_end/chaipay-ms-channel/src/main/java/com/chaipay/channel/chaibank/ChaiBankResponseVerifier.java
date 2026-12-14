package com.chaipay.channel.chaibank;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * 银行响应验签：证明「这条回复确实来自银行」。
 *
 * <p>银行用私钥对响应体签名，放在 {@code X-Bank-Signature}；这里用钉在配置里的银行公钥验。
 * 验不过直接抛异常——宁可当这笔失败，也不能拿一条被改过的应答码去入账。
 */
public class ChaiBankResponseVerifier implements ClientHttpRequestInterceptor {

    private final PublicKey bankPublicKey;
    private final String expectedKeyId;

    public ChaiBankResponseVerifier(ChaiBankProperties properties) {
        this.bankPublicKey = loadPublicKey(properties.bankPublicKey());
        this.expectedKeyId = properties.bankKeyId();
    }

    @Override
    public ClientHttpResponse intercept(org.springframework.http.HttpRequest request, byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        ClientHttpResponse response = execution.execute(request, body);
        byte[] payload = response.getBody().readAllBytes();
        String signature = response.getHeaders().getFirst("X-Bank-Signature");
        String keyId = response.getHeaders().getFirst("X-Bank-Key-Id");
        if (signature == null || signature.isBlank()) {
            throw new IllegalStateException("银行响应缺少签名头，疑似伪造或被代理改写");
        }
        if (expectedKeyId != null && !expectedKeyId.isBlank() && keyId != null && !expectedKeyId.equals(keyId)) {
            throw new IllegalStateException("银行响应密钥标识不匹配：" + keyId);
        }
        if (!verify(payload, signature)) {
            throw new IllegalStateException("银行响应签名校验不通过");
        }
        return new CachedResponse(response, payload);
    }

    private boolean verify(byte[] payload, String signature) {
        try {
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(bankPublicKey);
            verifier.update(payload);
            byte[] sig = Base64.getDecoder().decode(signature);
            if (verifier.verify(sig)) {
                return true;
            }
        } catch (Exception ignore) {
            // 换 P1363 编码再试：不同语言默认编码不一致
        }
        try {
            Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
            verifier.initVerify(bankPublicKey);
            verifier.update(payload);
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (Exception e) {
            return false;
        }
    }

    private static PublicKey loadPublicKey(String base64) {
        try {
            return KeyFactory.getInstance("EC")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (Exception e) {
            throw new IllegalStateException("银行公钥加载失败：" + e.getMessage(), e);
        }
    }

    /** 响应体已经读空，包一层把字节回放给上层的消息转换器。 */
    private record CachedResponse(ClientHttpResponse delegate, byte[] payload) implements ClientHttpResponse {

        @Override
        public HttpStatusCode getStatusCode() throws IOException {
            return delegate.getStatusCode();
        }

        @Override
        public String getStatusText() throws IOException {
            return delegate.getStatusText();
        }

        @Override
        public void close() {
            delegate.close();
        }

        @Override
        public InputStream getBody() {
            return new ByteArrayInputStream(payload);
        }

        @Override
        public HttpHeaders getHeaders() {
            return delegate.getHeaders();
        }
    }
}
