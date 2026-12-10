package com.chaipay.auth.entity;

import com.chaipay.common.id.SnowflakeId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

    @Column(nullable = false, length = 16)
    private String status = "ACTIVE";

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @Column(name = "last_login_ip", length = 64)
    private String lastLoginIp;

    @Column(name = "login_count", nullable = false)
    private int loginCount;

    @Column(name = "password_updated_at")
    private LocalDateTime passwordUpdatedAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
