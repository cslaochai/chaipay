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
@Table(name = "sys_role_permission",
        uniqueConstraints = @UniqueConstraint(name = "uk_sys_role_perm", columnNames = {"role_code", "perm_code"}),
        indexes = @Index(name = "idx_sys_role_perm_role", columnList = "role_code"))
@Getter
@Setter
@NoArgsConstructor
public class SysRolePermission {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "role_code", nullable = false, length = 40)
    private String roleCode;

    @Column(name = "perm_code", nullable = false, length = 64)
    private String permCode;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
