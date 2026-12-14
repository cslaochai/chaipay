package com.chaipay.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 开放网关限流：按「应用 + 分钟」做固定窗口计数，超限直接 429。
 *
 * <p>限的是商户侧调用，不是后台运营台：运营台一个人点不出压力，商户批量下单/重试才会把网关打穿。
 * 计数放本机内存，多实例部署时要换成 Redis 共享计数（演示环境不做）。
 *
 * <p>应答沿用网关错误结构，code=10010 表示请求过频，商户侧按此码退避重试。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class OpenApiRateLimitFilter extends OncePerRequestFilter {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 每分钟允许的请求数，0 表示关闭限流。 */
    @Value("${chaipay.openapi.rate-limit.per-minute:600}")
    private int perMinute;

    /** key = appId|分钟戳，value = 已用次数。 */
    private final Map<String, AtomicInteger> counters = new ConcurrentHashMap<>();

    /** 上一次清理的时间戳，避免 counters 无限增长。 */
    private volatile long lastSweep = Instant.now().getEpochSecond();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return perMinute <= 0 || !request.getRequestURI().startsWith("/openapi/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String appId = request.getParameter("app_id");
        if (appId == null || appId.isBlank()) {
            appId = request.getHeader("X-App-Id");
        }
        if (appId == null || appId.isBlank()) {
            appId = "anonymous@" + clientIp(request);
        }
        long minute = Instant.now().getEpochSecond() / 60;
        String key = appId + "|" + minute;
        int used = counters.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
        sweep(minute);

        if (used > perMinute) {
            log.warn("网关限流 appId={} used={} limit={} uri={}", appId, used, perMinute, request.getRequestURI());
            response.setStatus(429);
            response.setContentType("application/json;charset=UTF-8");
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("code", "10010");
            body.put("msg", "请求过于频繁，请稍后重试");
            body.put("limit", perMinute);
            body.put("used", used);
            response.getWriter().write(JSON.writeValueAsString(body));
            return;
        }
        chain.doFilter(request, response);
    }

    /** 每分钟丢一次上一分钟的计数，内存不会涨。 */
    private void sweep(long currentMinute) {
        if (currentMinute - lastSweep < 60) {
            return;
        }
        lastSweep = currentMinute;
        counters.keySet().removeIf(k -> {
            String[] parts = k.split("\\|");
            return parts.length == 2 && Long.parseLong(parts[1]) < currentMinute;
        });
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}