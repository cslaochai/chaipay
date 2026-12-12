package com.chaipay.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 运营台账号。口令只存 BCrypt 散列，任何接口都不回传该字段。
 */
@TableName("sys_user")
@Getter
@Setter
@NoArgsConstructor
public class SysUser {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String username;

    @TableField("real_name")
    private String realName;

    @TableField("password_hash")
    private String passwordHash;

    private String mobile;

    /** 所属部门，顶栏身份区展示用 */
    private String dept;

    /** 账号归属：PLATFORM 平台 / MERCHANT 商户 / AGENT 代理与服务商 */
    @TableField("subject_type")
    private Enums.SubjectType subjectType = Enums.SubjectType.PLATFORM;

    /** 归属主体号：商户号 merchant_no / 代理号 agent_no，平台账号为空 */
    @TableField("subject_no")
    private String subjectNo;

    private Enums.UserStatus status = Enums.UserStatus.ACTIVE;

    @TableField("last_login_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastLoginAt;

    @TableField("last_login_ip")
    private String lastLoginIp;

    @TableField("login_count")
    private int loginCount;

    @TableField("password_updated_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime passwordUpdatedAt;

    @TableField("updated_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
