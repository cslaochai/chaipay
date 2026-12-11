package com.chaipay.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前操作人。
 *
 * <p>只依赖 SecurityContext，不依赖具体登录实现，业务模块可以放心引用做审计留痕。
 * 取不到登录态时统一返回 SYSTEM，定时任务和内部调用沿用同一套审计入口。
 */
public final class CurrentOperator {

    private static final String SYSTEM = "SYSTEM";

    private CurrentOperator() {
    }

    /**
     * 当前登录用户名。
     *
     * @return 用户名；无登录态或匿名时返回 SYSTEM
     */
    public static String username() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return SYSTEM;
        }
        String name = auth.getName();
        if (name == null || name.isBlank() || "anonymousUser".equals(name)) {
            return SYSTEM;
        }
        return name;
    }
}
