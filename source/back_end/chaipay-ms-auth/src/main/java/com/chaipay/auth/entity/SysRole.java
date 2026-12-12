package com.chaipay.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
/**
 * 角色：权限的集合，用户挂角色即获得角色下的全部权限点。
 */

@TableName("sys_role")
@Getter
@Setter
@NoArgsConstructor
public class SysRole {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 角色编码，授权判断用。 */
    @TableField("role_code")
    private String roleCode;

    /** 角色名称。 */
    @TableField("role_name")
    private String roleName;

    /** PLATFORM / MERCHANT / AGENT，当前只启用 PLATFORM */
    @TableField("role_type")
    private Enums.SubjectType roleType = Enums.SubjectType.PLATFORM;

    /** 状态：启用 / 停用。 */
    private Enums.RoleStatus status = Enums.RoleStatus.ENABLED;

    /** 备注。 */
    private String remark;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
