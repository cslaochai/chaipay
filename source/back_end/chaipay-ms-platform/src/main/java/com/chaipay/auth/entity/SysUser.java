package com.chaipay.auth.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 运营台账号。口令只存 BCrypt 散列，任何接口都不回传该字段。
 */
@Entity
@Table(name = "sys_user", uniqueConstraints = @UniqueConstraint(name = "uk_sys_user_username", columnNames = "username"))
@Getter
@Setter
@NoArgsConstructor
public class SysUser {

    @Id
    @SnowflakeId
    private Long id;

    @Column(nullable = false, length = 40)
    private String username;

    @Column(name = "real_name", nullable = false, length = 40)
    private String realName;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Column(length = 20)
    private String mobile;

    /** 所属部门，顶栏身份区展示用 */
    @Column(length = 60)
    private String dept;

    /** 账号归属：PLATFORM 平台 / MERCHANT 商户 / AGENT 代理与服务商 */
    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 16)
    private Enums.SubjectType subjectType = Enums.SubjectType.PLATFORM;

    /** 归属主体号：商户号 merchant_no / 代理号 agent_no，平台账号为空 */
    @Column(name = "subject_no", length = 40)
    private String subjectNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.UserStatus status = Enums.UserStatus.ACTIVE;

    @Column(name = "last_login_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastLoginAt;

    @Column(name = "last_login_ip", length = 64)
    private String lastLoginIp;

    @Column(name = "login_count", nullable = false)
    private int loginCount;

    @Column(name = "password_updated_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime passwordUpdatedAt;

    @Column(name = "updated_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
