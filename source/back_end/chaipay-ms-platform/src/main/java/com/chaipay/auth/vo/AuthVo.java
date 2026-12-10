package com.chaipay.auth.vo;

import java.time.LocalDateTime;
import java.util.List;

public final class AuthVo {

    private AuthVo() {
    }

    public record LoginVo(String token, long expiresIn, UserVo user,
                          List<String> roles, List<String> permissions) {
    }

    public record UserVo(Long id, String username, String realName, String mobile, String dept,
                         String status, List<String> roleCodes, List<String> roleNames,
                         LocalDateTime lastLoginAt, String lastLoginIp, int loginCount,
                         LocalDateTime createdAt) {
    }

    public record MenuVo(String code, String name, String path, String icon, List<MenuVo> children) {
    }

    public record RoleVo(String roleCode, String roleName, String roleType, String status,
                         String remark, List<String> permCodes, long userCount) {
    }

    public record PermissionVo(String permCode, String permName, String permType,
                               String parentCode, int sortNo) {
    }

    public record LoginLogVo(Long id, String logNo, String username, String ip, String userAgent,
                             String result, String message, LocalDateTime loggedAt) {
    }
}
