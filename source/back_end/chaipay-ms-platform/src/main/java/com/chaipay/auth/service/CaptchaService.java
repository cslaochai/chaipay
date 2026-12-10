package com.chaipay.auth.service;

import com.chaipay.common.exception.BizException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 图形验证码：内存存储、一次性消费、5 分钟过期。
 * 单机演示够用；多实例部署时换成 Redis，键为 captchaId。
 */
@Service
public class CaptchaService {

    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final long TTL_MILLIS = 5 * 60 * 1000L;
    private static final int LENGTH = 4;

    /** 演示环境允许把验证码明文回传给前端自动填充；生产置 false，验证码只在服务端可见 */
    @org.springframework.beans.factory.annotation.Value("${chaipay.auth.captcha-reveal:true}")
    private boolean revealEnabled;

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Entry> store = new ConcurrentHashMap<>();

    /**
     * 生成图形验证码，答案缓存一段时间。
     */
    public CaptchaView create() {
        return create(false);
    }

    /**
     * @param reveal 是否回传明文验证码：仅演示环境且开关打开时生效，用于登录页自动填充
     */
    public CaptchaView create(boolean reveal) {
        long now = System.currentTimeMillis();
        store.entrySet().removeIf(e -> e.getValue().expireAt < now);

        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        String id = UUID.randomUUID().toString().replace("-", "");
        String text = code.toString();
        store.put(id, new Entry(text, now + TTL_MILLIS));

        String svg = svg(text);
        String dataUri = "data:image/svg+xml;base64,"
                + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
        return new CaptchaView(id, dataUri, TTL_MILLIS / 1000, reveal && revealEnabled ? text : null);
    }

    /**
     * 校验验证码，一次性使用，校验后立即失效。
     */
    public void verify(String captchaId, String input) {
        if (captchaId == null || input == null || input.isBlank()) {
            throw new BizException("请输入验证码");
        }
        Entry entry = store.remove(captchaId);
        if (entry == null || entry.expireAt < System.currentTimeMillis()) {
            throw new BizException("验证码已过期，请刷新后重试");
        }
        if (!entry.code.equalsIgnoreCase(input.trim())) {
            throw new BizException("验证码错误");
        }
    }

    private String svg(String code) {
        StringBuilder sb = new StringBuilder();
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"110\" height=\"40\" viewBox=\"0 0 110 40\">");
        sb.append("<rect width=\"110\" height=\"40\" rx=\"4\" fill=\"#eef5fc\"/>");
        for (int i = 0; i < 5; i++) {
            sb.append("<line x1=\"").append(random.nextInt(110))
                    .append("\" y1=\"").append(random.nextInt(40))
                    .append("\" x2=\"").append(random.nextInt(110))
                    .append("\" y2=\"").append(random.nextInt(40))
                    .append("\" stroke=\"").append(color()).append("\" stroke-width=\"1\" opacity=\"0.55\"/>");
        }
        for (int i = 0; i < code.length(); i++) {
            int x = 14 + i * 24 + random.nextInt(4);
            int y = 28 + random.nextInt(4) - 2;
            int rotate = random.nextInt(24) - 12;
            sb.append("<text x=\"").append(x).append("\" y=\"").append(y)
                    .append("\" font-family=\"Consolas,Menlo,monospace\" font-size=\"22\" font-weight=\"700\" ")
                    .append("fill=\"").append(color()).append("\" transform=\"rotate(")
                    .append(rotate).append(" ").append(x).append(" ").append(y).append(")\">")
                    .append(code.charAt(i)).append("</text>");
        }
        sb.append("</svg>");
        return sb.toString();
    }

    private String color() {
        String[] colors = {"#0b4f8a", "#1269b5", "#0e9488", "#7a4b12", "#2f5d8a"};
        return colors[random.nextInt(colors.length)];
    }

    /** code 仅在演示环境主动要求时才返回，正常出图时为 null */
    public record CaptchaView(String captchaId, String image, long expiresIn, String code) {
    }

    private record Entry(String code, long expireAt) {
    }
}
