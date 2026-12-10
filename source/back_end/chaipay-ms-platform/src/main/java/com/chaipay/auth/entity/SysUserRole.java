package com.chaipay.auth.entity;

import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "sys_user_role",
        uniqueConstraints = @UniqueConstraint(name = "uk_sys_user_role", columnNames = {"user_id", "role_code"}),
        indexes = @Index(name = "idx_sys_user_role_user", columnList = "user_id"))
/**
 * 用户-角色关联：多对多的中间表，一个用户可同时挂多个角色。
 */
@Getter
@Setter
@NoArgsConstructor
public class SysUserRole {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "role_code", nullable = false, length = 40)
    private String roleCode;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
