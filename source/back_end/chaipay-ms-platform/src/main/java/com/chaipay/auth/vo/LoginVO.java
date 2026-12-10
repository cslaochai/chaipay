package com.chaipay.auth.vo;

import java.util.List;

/** 登录成功出参：token 与角色、权限码 */
public record LoginVO(String token, long expiresIn, UserVO user,
                      List<String> roles, List<String> permissions) {
}
