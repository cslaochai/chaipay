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

@Entity
@Table(name = "sys_role", uniqueConstraints = @UniqueConstraint(name = "uk_sys_role_role_code", columnNames = "role_code"))
@Getter
@Setter
@NoArgsConstructor
public class SysRole {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "role_code", nullable = false, length = 40)
    private String roleCode;

    @Column(name = "role_name", nullable = false, length = 60)
    private String roleName;

    /** PLATFORM / MERCHANT / AGENT，当前只启用 PLATFORM */
    @Column(name = "role_type", nullable = false, length = 16)
    private String roleType = "PLATFORM";

    @Column(nullable = false, length = 16)
    private String status = "ENABLED";

    @Column(length = 200)
    private String remark;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
