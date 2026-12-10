package com.chaipay.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/** 用户新增/编辑入参 */
public record UserUpsertDTO(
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
