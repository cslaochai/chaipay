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
 * 角色：权限的集合，用户挂角色即获得角色下的全部权限点。
 */

@Entity
@Table(name = "sys_role", uniqueConstraints = @UniqueConstraint(name = "uk_sys_role_role_code", columnNames = "role_code"))
@Getter
@Setter
@NoArgsConstructor
public class SysRole {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 角色编码，授权判断用。 */
    @Column(name = "role_code", nullable = false, length = 40)
    private String roleCode;

    /** 角色名称。 */
    @Column(name = "role_name", nullable = false, length = 60)
    private String roleName;

    /** PLATFORM / MERCHANT / AGENT，当前只启用 PLATFORM */
    @Enumerated(EnumType.STRING)
    @Column(name = "role_type", nullable = false, length = 16)
    private Enums.SubjectType roleType = Enums.SubjectType.PLATFORM;

    /** 状态：启用 / 停用。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.RoleStatus status = Enums.RoleStatus.ENABLED;

    /** 备注。 */
    @Column(length = 200)
    private String remark;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
