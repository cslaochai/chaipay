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
@Table(name = "sys_menu",
        uniqueConstraints = @UniqueConstraint(name = "uk_sys_menu_code", columnNames = "menu_code"),
        indexes = @Index(name = "idx_sys_menu_parent", columnList = "parent_code"))
@Getter
@Setter
@NoArgsConstructor
public class SysMenu {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "menu_code", nullable = false, length = 40)
    private String menuCode;

    @Column(name = "menu_name", nullable = false, length = 60)
    private String menuName;

    /** 分组菜单为空串，页面菜单为前端路由 */
    @Column(nullable = false, length = 200)
    private String path = "";

    @Column(name = "parent_code", length = 40)
    private String parentCode;

    /** 前端图标名，与 lib/menuIcons.js 的键一致 */
    @Column(length = 40)
    private String icon;

    /** 页面菜单要求的权限编码；分组为空 */
    @Column(name = "perm_code", length = 64)
    private String permCode;

    @Column(name = "sort_no", nullable = false)
    private int sortNo;

    @Column(nullable = false)
    private boolean visible = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
