package com.chaipay.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 角色新增/编辑入参 */
public record RoleUpsertDTO(
        @NotBlank(message = "请输入角色编码")
        @Pattern(regexp = "^[0-9A-Z][0-9A-Z_]{1,39}$", message = "角色编码 2-40 位数字/大写字母/下划线（新增时系统自动生成）")
        String roleCode,
        @NotBlank(message = "请输入角色名称") String roleName,
        String roleType,
        String remark,
        String status) {
}
