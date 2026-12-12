package com.chaipay.auth.vo;

import java.util.List;

/** 菜单树出参 */
public record MenuVO(String code, String name, String path, String icon, List<MenuVO> children) {
}
