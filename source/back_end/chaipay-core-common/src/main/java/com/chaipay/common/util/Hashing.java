package com.chaipay.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 摘要工具。目前只有一处用途：给请求体算指纹，让幂等键与请求内容绑定。
 */
public final class Hashing {

    private Hashing() {
    }

    /**
     * 幂等键比对用请求体指纹，防止「同一个 key 换了金额再来一次」的重复扣款。
     */
    public static String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}