package com.chaipay.audit.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;

/**
 * 请求体缓存：Controller 读走 @RequestBody 之后流就空了，审计要拿原文只能先包一层。
 * 只包写请求，GET 不涉及。
 */
@Component
public class AuditBodyCachingFilter extends OncePerRequestFilter {

    /** 超过这个长度不缓存，避免大报文占内存 */
    private static final int MAX_BODY = 64 * 1024;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        boolean write = "POST".equals(request.getMethod()) || "PUT".equals(request.getMethod())
                || "PATCH".equals(request.getMethod()) || "DELETE".equals(request.getMethod());
        if (!write || !request.getRequestURI().startsWith("/api/") || request.getContentLengthLong() > MAX_BODY) {
            chain.doFilter(request, response);
            return;
        }
        chain.doFilter(new ContentCachingRequestWrapper(request, MAX_BODY), response);
    }
}
