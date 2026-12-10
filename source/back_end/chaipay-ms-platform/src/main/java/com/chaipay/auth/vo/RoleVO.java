package com.chaipay.auth.vo;

import java.util.List;

/** 角色出参 */
public record RoleVO(String roleCode, String roleName, String roleType, String status,
                     String remark, List<String> permCodes, long userCount) {
}
