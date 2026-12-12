package com.chaipay.auth.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** 角色授权入参 */
public record RolePermDTO(@NotEmpty(message = "至少选择一个权限") List<String> permCodes) {
}
