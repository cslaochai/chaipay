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
/**
 * 权限点：后端接口的授权标识（如 system:user:edit），角色通过它获得访问资格。
 */

@TableName("sys_permission")
@Getter
@Setter
@NoArgsConstructor
public class SysPermission {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("perm_code")
    private String permCode;

    @TableField("perm_name")
    private String permName;

    /** MENU / BUTTON / API */
    @TableField("perm_type")
    private String permType = "MENU";

    /** 所属模块，前端权限树按它分组 */
    @TableField("parent_code")
    private String parentCode;

    @TableField("sort_no")
    private int sortNo;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
