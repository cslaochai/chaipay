package com.chaipay.auth.service;

import com.chaipay.auth.dto.AuthDtos;
import com.chaipay.auth.entity.SysPermission;
import com.chaipay.auth.entity.SysRole;
import com.chaipay.auth.entity.SysRolePermission;
import com.chaipay.auth.repository.SysPermissionRepository;
import com.chaipay.auth.repository.SysRolePermissionRepository;
import com.chaipay.auth.repository.SysRoleRepository;
import com.chaipay.auth.repository.SysUserRoleRepository;
import com.chaipay.auth.vo.AuthVo;
import com.chaipay.common.BizException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RoleAdminService {

    /** 超级管理员角色编码（与 HIS 一致：角色编码用数字编号，不用英文常量） */
    private static final String SUPER_ADMIN = "10001";

    private final SysRoleRepository roles;
    private final SysPermissionRepository permissions;
    private final SysRolePermissionRepository rolePermissions;
    private final SysUserRoleRepository userRoles;

    public RoleAdminService(SysRoleRepository roles, SysPermissionRepository permissions,
                            SysRolePermissionRepository rolePermissions, SysUserRoleRepository userRoles) {
        this.roles = roles;
        this.permissions = permissions;
        this.rolePermissions = rolePermissions;
        this.userRoles = userRoles;
    }

    public List<AuthVo.RoleVo> list() {
        return roles.findAllByOrderByRoleCodeAsc().stream()
                .map(role -> new AuthVo.RoleVo(role.getRoleCode(), role.getRoleName(), role.getRoleType(),
                        role.getStatus(), role.getRemark(), permCodes(role.getRoleCode()),
                        userRoles.countByRoleCode(role.getRoleCode())))
                .toList();
    }

    public List<AuthVo.PermissionVo> permissions() {
        return permissions.findAllByOrderBySortNoAsc().stream()
                .map(p -> new AuthVo.PermissionVo(p.getPermCode(), p.getPermName(), p.getPermType(),
                        p.getParentCode(), p.getSortNo()))
                .toList();
    }

    @Transactional
    public AuthVo.RoleVo create(AuthDtos.RoleUpsertRequest request) {
        if (roles.existsByRoleCode(request.roleCode())) {
            throw new BizException("角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setRoleCode(request.roleCode());
        role.setRoleName(request.roleName());
        role.setRoleType(request.roleType() == null ? "PLATFORM" : request.roleType());
        role.setStatus(request.status() == null ? "ENABLED" : request.status());
        role.setRemark(request.remark());
        roles.save(role);
        return toVo(role);
    }

    @Transactional
    public AuthVo.RoleVo update(String roleCode, AuthDtos.RoleUpsertRequest request) {
        SysRole role = roles.findByRoleCode(roleCode).orElseThrow(() -> new BizException("角色不存在"));
        if (SUPER_ADMIN.equals(roleCode) && "DISABLED".equals(request.status())) {
            throw new BizException("超级管理员角色不能停用");
        }
        role.setRoleName(request.roleName());
        role.setRemark(request.remark());
        if (request.status() != null) {
            role.setStatus(request.status());
        }
        roles.save(role);
        return toVo(role);
    }

    @Transactional
    public void savePermissions(String roleCode, List<String> permCodes) {
        if (SUPER_ADMIN.equals(roleCode)) {
            throw new BizException("超级管理员默认拥有全部权限，不允许修改");
        }
        SysRole role = roles.findByRoleCode(roleCode).orElseThrow(() -> new BizException("角色不存在"));
        if (!"ENABLED".equals(role.getStatus())) {
            throw new BizException("角色已停用，不能授权");
        }
        Set<String> all = permissions.findAllByOrderBySortNoAsc().stream()
                .map(SysPermission::getPermCode)
                .collect(Collectors.toSet());
        List<String> distinct = permCodes.stream().distinct().toList();
        for (String code : distinct) {
            if (!all.contains(code)) {
                throw new BizException("权限点不存在：" + code);
            }
        }
        rolePermissions.deleteByRoleCode(roleCode);
        for (String code : distinct) {
            SysRolePermission link = new SysRolePermission();
            link.setRoleCode(roleCode);
            link.setPermCode(code);
            rolePermissions.save(link);
        }
    }

    private AuthVo.RoleVo toVo(SysRole role) {
        return new AuthVo.RoleVo(role.getRoleCode(), role.getRoleName(), role.getRoleType(),
                role.getStatus(), role.getRemark(), permCodes(role.getRoleCode()),
                userRoles.countByRoleCode(role.getRoleCode()));
    }

    private List<String> permCodes(String roleCode) {
        return rolePermissions.findByRoleCode(roleCode).stream()
                .map(SysRolePermission::getPermCode).distinct().toList();
    }
}
