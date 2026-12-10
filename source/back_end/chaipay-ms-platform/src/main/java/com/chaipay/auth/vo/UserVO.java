package com.chaipay.auth.vo;

import java.time.LocalDateTime;
import java.util.List;

/** 用户出参 */
public record UserVO(Long id, String username, String realName, String mobile, String dept,
                     String subjectType, String subjectNo,
                     String status, List<String> roleCodes, List<String> roleNames,
                     LocalDateTime lastLoginAt, String lastLoginIp, int loginCount,
                     LocalDateTime createdAt) {
}
