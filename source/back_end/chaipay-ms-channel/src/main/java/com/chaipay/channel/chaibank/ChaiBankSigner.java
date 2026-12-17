package com.chaipay.channel.chaibank;

import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Security;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Enumeration;
import java.util.UUID;

/**
 * 机机接口签名器：给每个发往银行的请求加签名头。
 *
 * <pre>
 * canonical = METHOD + "\n" + path(含 query) + "\n" + timestamp + "\n" + nonce + "\n" + sha256Hex(body)
 * X-Signature = Base64( 签名算法( canonical, 本平台私钥 ) )
 * </pre>
 *
 * <p>两种持钥方式：
 * <ol>
 *   <li><b>证书方式</b>（生产主流）：配 {@code chaibank.client-keystore}（CA 签发的 p12），
 *       私钥和证书一起用，请求自动带 {@code X-Client-Cert}。行方按证书链认人。</li>
 *   <li><b>裸私钥方式</b>（演示/未上 CA 时）：配 {@code chaibank.sign-private-key}，
 *       请求带 {@code X-Key-Id}，行方按 partner_key 台账里的公钥验。</li>
 * </ol>
 *
 * <p>签名算法按私钥类型自动选：国密 SM2 私钥用 {@code SM3withSM2}，其余 EC 用 {@code SHA256withECDSA}。
 * 行方两种都认，所以换证书体系不用改接入代码。
 */
public class ChaiBankSigner implements ClientHttpRequestInterceptor {

    /** 国密签名算法。 */
    private static final String SM3_WITH_SM2 = "SM3withSM2";

    /** 国密推荐曲线 OID：sm2p256v1。 */
    private static final String SM2_CURVE = "1.2.156.10197.1.301";

    private final String partnerId;
    private final String keyId;
    private final String clientCertPem;
    private final PrivateKey privateKey;
    private final String signAlg;

    public ChaiBankSigner(ChaiBankProperties properties) {
        this.partnerId = properties.partnerId();
        this.keyId = properties.keyId();

        PrivateKey key = null;
        String cert = properties.clientCertPem();
        if (properties.clientKeystore() != null && !properties.clientKeystore().isBlank()) {
            // 证书方式：私钥与证书都从 p12 里取，配置里的 cert 只是兜底
            KeyStore store = loadKeystore(properties);
            key = keyFromKeystore(store, properties);
            if (cert == null || cert.isBlank()) {
                cert = certFromKeystore(store);
            }
        }
        if (key == null && properties.signPrivateKey() != null && !properties.signPrivateKey().isBlank()) {
            key = loadKey(properties.signPrivateKey());
        }
        this.clientCertPem = cert;
        this.privateKey = key;
        this.signAlg = key == null ? null : pickAlg(key);
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        if (privateKey != null) {
            String path = request.getURI().getRawPath()
                    + (request.getURI().getRawQuery() == null ? "" : "?" + request.getURI().getRawQuery());
            String timestamp = String.valueOf(Instant.now().getEpochSecond());
            String nonce = UUID.randomUUID().toString().replace("-", "");
            String canonical = request.getMethod().name() + "\n" + path + "\n" + timestamp + "\n" + nonce
                    + "\n" + sha256Hex(body);
            request.getHeaders().set("X-Partner-Id", partnerId);
            request.getHeaders().set("X-Key-Id", keyId);
            request.getHeaders().set("X-Timestamp", timestamp);
            request.getHeaders().set("X-Nonce", nonce);
            request.getHeaders().set("X-Signature", sign(canonical));
        }
        // 行方开了证书接入（chaibank.ca.require-cert）就必须带，HTTP 头不能有换行，PEM 压成单行
        if (clientCertPem != null && !clientCertPem.isBlank()) {
            request.getHeaders().set("X-Client-Cert", clientCertPem.trim().replace("\n", "").replace("\r", ""));
        }
        return execution.execute(request, body);
    }

    /** 签名，任何异常都抛出，不能默默发一个没签名的请求出去。 */
    private String sign(String canonical) {
        try {
            Signature signer = Signature.getInstance(signAlg);
            signer.initSign(privateKey);
            signer.update(canonical.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (Exception e) {
            throw new IllegalStateException("银行接口签名失败：" + e.getMessage(), e);
        }
    }

    /** 按私钥类型选签名算法：SM2 曲线走国密，其余走 ECDSA。 */
    private static String pickAlg(PrivateKey key) {
        String alg = key.getAlgorithm();
        if ("RSA".equalsIgnoreCase(alg)) {
            return "SHA256withRSA";
        }
        if (isSm2(key)) {
            ensureBc();
            return SM3_WITH_SM2;
        }
        return "SHA256withECDSA";
    }

    /** 从 PKCS8 结构里读曲线 OID，判断是不是 SM2 私钥。 */
    private static boolean isSm2(PrivateKey key) {
        try {
            PrivateKeyInfo info = PrivateKeyInfo.getInstance(key.getEncoded());
            ASN1Encodable params = info.getPrivateKeyAlgorithm().getParameters();
            if (params instanceof ASN1ObjectIdentifier oid) {
                return SM2_CURVE.equals(oid.getId());
            }
            return SM2_CURVE.equals(info.getPrivateKeyAlgorithm().getAlgorithm().getId());
        } catch (Exception e) {
            return false;
        }
    }

    /** 注册 BC，SM3withSM2、SM2 曲线私钥都要它。 */
    private static void ensureBc() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private static KeyStore loadKeystore(ChaiBankProperties properties) {
        try {
            ensureBc();
            Path path = Path.of(properties.clientKeystore());
            String type = properties.clientKeystoreType() == null || properties.clientKeystoreType().isBlank()
                    ? "PKCS12" : properties.clientKeystoreType();
            // 必须用 BC 读 PKCS12：JDK 自己的实现解析国密 SM2 证书会报 Unknown named curve
            KeyStore store = KeyStore.getInstance(type, BouncyCastleProvider.PROVIDER_NAME);
            char[] pwd = properties.clientKeystorePassword() == null
                    ? new char[0] : properties.clientKeystorePassword().toCharArray();
            try (var in = Files.newInputStream(path)) {
                store.load(in, pwd);
            }
            return store;
        } catch (Exception e) {
            throw new IllegalStateException("银行客户端密钥库加载失败：" + e.getMessage(), e);
        }
    }

    /** 从密钥库取私钥，配了别名用别名，否则取第一把能用的。 */
    private static PrivateKey keyFromKeystore(KeyStore store, ChaiBankProperties properties) {
        try {
            char[] pwd = properties.clientKeystorePassword() == null
                    ? new char[0] : properties.clientKeystorePassword().toCharArray();
            String alias = properties.clientKeystoreAlias();
            if (alias != null && !alias.isBlank()) {
                return (PrivateKey) store.getKey(alias, pwd);
            }
            Enumeration<String> aliases = store.aliases();
            while (aliases.hasMoreElements()) {
                String one = aliases.nextElement();
                if (store.isKeyEntry(one)) {
                    return (PrivateKey) store.getKey(one, pwd);
                }
            }
            throw new IllegalStateException("密钥库里没有私钥条目");
        } catch (Exception e) {
            throw new IllegalStateException("银行客户端私钥读取失败：" + e.getMessage(), e);
        }
    }

    /** 从密钥库取叶子证书，转成 PEM。 */
    private static String certFromKeystore(KeyStore store) {
        try {
            Enumeration<String> aliases = store.aliases();
            while (aliases.hasMoreElements()) {
                String one = aliases.nextElement();
                if (store.isKeyEntry(one)) {
                    X509Certificate cert = (X509Certificate) store.getCertificate(one);
                    return toPem(cert.getEncoded());
                }
            }
            throw new IllegalStateException("密钥库里没有证书条目");
        } catch (Exception e) {
            throw new IllegalStateException("银行客户端证书读取失败：" + e.getMessage(), e);
        }
    }

    /** 裸私钥：PKCS8 的 Base64，EC 私钥国密曲线也能解。 */
    private static PrivateKey loadKey(String base64) {        try {
            ensureBc();
            byte[] der = Base64.getDecoder().decode(base64);
            PrivateKeyInfo info = PrivateKeyInfo.getInstance(der);
            String oid = info.getPrivateKeyAlgorithm().getAlgorithm().getId();
            if ("1.2.840.113549.1.1.1".equals(oid)) {
                return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            }
            return KeyFactory.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME)
                    .generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException("银行接口私钥加载失败：" + e.getMessage(), e);
        }
    }

    private static String toPem(byte[] der) {
        String b64 = Base64.getEncoder().encodeToString(der);
        StringBuilder sb = new StringBuilder("-----BEGIN CERTIFICATE-----\n");
        for (int i = 0; i < b64.length(); i += 64) {
            sb.append(b64, i, Math.min(i + 64, b64.length())).append('\n');
        }
        return sb.append("-----END CERTIFICATE-----").toString();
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
