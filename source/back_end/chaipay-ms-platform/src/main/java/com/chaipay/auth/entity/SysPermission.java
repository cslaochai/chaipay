package com.chaipay.auth.entity;

import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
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
 * 权限点：后端接口的授权标识（如 system:user:edit），角色通过它获得访问资格。
 */

@Entity
@Table(name = "sys_permission", uniqueConstraints = @UniqueConstraint(name = "uk_sys_permission_code", columnNames = "perm_code"))
@Getter
@Setter
@NoArgsConstructor
public class SysPermission {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "perm_code", nullable = false, length = 64)
    private String permCode;

    @Column(name = "perm_name", nullable = false, length = 80)
    private String permName;

    /** MENU / BUTTON / API */
    @Column(name = "perm_type", nullable = false, length = 16)
    private String permType = "MENU";

    /** 所属模块，前端权限树按它分组 */
    @Column(name = "parent_code", length = 64)
    private String parentCode;

    @Column(name = "sort_no", nullable = false)
    private int sortNo;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
