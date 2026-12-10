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
@Table(name = "sys_menu",
        uniqueConstraints = @UniqueConstraint(name = "uk_sys_menu_code", columnNames = "menu_code"),
        indexes = @Index(name = "idx_sys_menu_parent", columnList = "parent_code"))
/**
 * 菜单：前端左侧导航的一个节点，可指向路由路径，目录类型同时充当权限分组。
 */
@Getter
@Setter
@NoArgsConstructor
public class SysMenu {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 菜单编码，权限分组也用它。 */
    @Column(name = "menu_code", nullable = false, length = 40)
    private String menuCode;

    /** 菜单名称。 */
    @Column(name = "menu_name", nullable = false, length = 60)
    private String menuName;

    /** 分组菜单为空串，页面菜单为前端路由 */
    @Column(nullable = false, length = 200)
    private String path = "";

    /** 上级菜单编码，顶级为空。 */
    @Column(name = "parent_code", length = 40)
    private String parentCode;

    /** 前端图标名，与 lib/menuIcons.js 的键一致 */
    @Column(length = 40)
    private String icon;

    /** 页面菜单要求的权限编码；分组为空 */
    @Column(name = "perm_code", length = 64)
    private String permCode;

    /** 排序号，越小越靠前。 */
    @Column(name = "sort_no", nullable = false)
    private int sortNo;

    /** 是否在导航中显示。 */
    @Column(nullable = false)
    private boolean visible = true;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
