package com.chaipay.auth.entity;

import com.chaipay.common.id.SnowflakeId;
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
    private LocalDateTime createdAt = LocalDateTime.now();
}
