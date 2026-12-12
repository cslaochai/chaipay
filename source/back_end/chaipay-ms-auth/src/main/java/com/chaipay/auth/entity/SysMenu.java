package com.chaipay.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@TableName("sys_menu")
/**
 * 菜单：前端左侧导航的一个节点，可指向路由路径，目录类型同时充当权限分组。
 */
@Getter
@Setter
@NoArgsConstructor
public class SysMenu {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 菜单编码，权限分组也用它。 */
    @TableField("menu_code")
    private String menuCode;

    /** 菜单名称。 */
    @TableField("menu_name")
    private String menuName;

    /** 分组菜单为空串，页面菜单为前端路由 */
    private String path = "";

    /** 上级菜单编码，顶级为空。 */
    @TableField("parent_code")
    private String parentCode;

    /** 前端图标名，与 lib/menuIcons.js 的键一致 */
    private String icon;

    /** 页面菜单要求的权限编码；分组为空 */
    @TableField("perm_code")
    private String permCode;

    /** 排序号，越小越靠前。 */
    @TableField("sort_no")
    private int sortNo;

    /** 是否在导航中显示。 */
    private boolean visible = true;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
