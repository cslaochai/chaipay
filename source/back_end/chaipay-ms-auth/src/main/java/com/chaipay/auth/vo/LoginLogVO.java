package com.chaipay.auth.vo;

import java.time.LocalDateTime;

/** 登录日志出参 */
public record LoginLogVO(Long id, String logNo, String username, String ip, String userAgent,
                         String result, String message, LocalDateTime loggedAt) {
}
