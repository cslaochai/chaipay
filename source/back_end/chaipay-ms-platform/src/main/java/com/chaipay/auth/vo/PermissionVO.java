package com.chaipay.auth.vo;

/** 权限点出参 */
public record PermissionVO(String permCode, String permName, String permType,
                           String parentCode, int sortNo) {
}
