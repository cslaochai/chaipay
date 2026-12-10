package com.chaipay.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "请输入用户名") String username,
            @NotBlank(message = "请输入密码") String password,
            String captchaId,
            String captchaCode,
            Boolean demo) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "请输入原密码") String oldPassword,
            @NotBlank(message = "请输入新密码")
            @Size(min = 8, max = 64, message = "新密码长度需在 8-64 位") String newPassword) {
    }

    public record UserUpsertRequest(
            @NotBlank(message = "请输入登录名")
            @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9_]{2,39}$", message = "登录名需以字母开头，3-40 位字母数字下划线")
            String username,
            @NotBlank(message = "请输入姓名") String realName,
            String mobile,
            String dept,
            @NotEmpty(message = "至少选择一个角色") List<String> roleCodes,
            String status,
            String password) {
    }

    public record StatusRequest(@NotBlank(message = "请选择状态") String status) {
    }

    public record PasswordResetRequest(
            @NotBlank(message = "请输入新密码")
            @Size(min = 8, max = 64, message = "新密码长度需在 8-64 位") String password) {
    }

    public record RoleUpsertRequest(
            @NotBlank(message = "请输入角色编码")
            @Pattern(regexp = "^[0-9A-Z][0-9A-Z_]{1,39}$", message = "角色编码 2-40 位数字/大写字母/下划线（新增时系统自动生成）")
            String roleCode,
            @NotBlank(message = "请输入角色名称") String roleName,
            String roleType,
            String remark,
            String status) {
    }

    public record RolePermRequest(@NotEmpty(message = "至少选择一个权限") List<String> permCodes) {
    }
}
