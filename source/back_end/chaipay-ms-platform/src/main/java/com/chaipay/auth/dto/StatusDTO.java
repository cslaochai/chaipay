package com.chaipay.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** 启停用入参 */
public record StatusDTO(@NotBlank(message = "请选择状态") String status) {
}
