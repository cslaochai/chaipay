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
    private LocalDateTime createdAt = LocalDateTime.now();
}
