package com.chaipay.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** 登录入参 */
public record LoginDTO(
        @NotBlank(message = "请输入用户名") String username,
        @NotBlank(message = "请输入密码") String password,
        String captchaId,
        String captchaCode,
        Boolean demo) {
}
