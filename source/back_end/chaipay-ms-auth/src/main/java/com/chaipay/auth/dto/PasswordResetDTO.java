package com.chaipay.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 重置密码入参 */
public record PasswordResetDTO(
        @NotBlank(message = "请输入新密码")
        @Size(min = 8, max = 64, message = "新密码长度需在 8-64 位") String password) {
}
