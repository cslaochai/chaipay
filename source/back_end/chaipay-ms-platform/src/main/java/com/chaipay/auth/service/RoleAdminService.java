package com.chaipay.auth.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.auth.dto.RoleUpsertDTO;
import com.chaipay.auth.entity.SysPermission;
import com.chaipay.auth.entity.SysRole;
import com.chaipay.auth.entity.SysRolePermission;
import com.chaipay.auth.repository.SysPermissionRepository;
import com.chaipay.auth.repository.SysRolePermissionRepository;
import com.chaipay.auth.repository.SysRoleRepository;
import com.chaipay.auth.repository.SysUserRoleRepository;
import com.chaipay.auth.vo.PermissionVO;
import com.chaipay.auth.vo.RoleVO;
import com.chaipay.common.exception.BizException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
/**
 * 角色管理服务：角色的增改、权限点查询与按角色重建授权关系。
 */

@Service
public class RoleAdminService {

    /** 平台管理员角色编码（与 HIS 一致：角色编码用数字编号，不用英文常量） */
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

    /**
     * 角色列表，附带已分配的权限码。
     */
    public List<RoleVO> list() {
        return roles.findAllByOrderByRoleCodeAsc().stream()
                .map(role -> new RoleVO(role.getRoleCode(), role.getRoleName(), role.getRoleType().name(),
                        role.getStatus().name(), role.getRemark(), permCodes(role.getRoleCode()),
                        userRoles.countByRoleCode(role.getRoleCode())))
                .toList();
    }

    /**
     * 全部权限点。
     */
    public List<PermissionVO> permissions() {
        return permissions.findAllByOrderBySortNoAsc().stream()
                .map(p -> new PermissionVO(p.getPermCode(), p.getPermName(), p.getPermType(),
                        p.getParentCode(), p.getSortNo()))
                .toList();
    }

    /**
     * 新建角色，编码不可重复。
     */
    @Transactional
    public RoleVO create(RoleUpsertDTO request) {
        if (roles.existsByRoleCode(request.roleCode())) {
            throw new BizException("角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setRoleCode(request.roleCode());
        role.setRoleName(request.roleName());
        role.setRoleType(request.roleType() == null
                ? Enums.SubjectType.PLATFORM : Enums.SubjectType.valueOf(request.roleType().toUpperCase()));
        role.setStatus(request.status() == null
                ? Enums.RoleStatus.ENABLED : Enums.RoleStatus.valueOf(request.status().toUpperCase()));
        role.setRemark(request.remark());
        roles.save(role);
        return toVo(role);
    }

    /**
     * 修改角色名称与描述。
     */
    @Transactional
    public RoleVO update(String roleCode, RoleUpsertDTO request) {
        SysRole role = roles.findByRoleCode(roleCode).orElseThrow(() -> new BizException("角色不存在"));
        if (SUPER_ADMIN.equals(roleCode) && "DISABLED".equals(request.status())) {
            throw new BizException("平台管理员角色不能停用");
        }
        role.setRoleName(request.roleName());
        role.setRemark(request.remark());
        if (request.status() != null) {
            role.setStatus(Enums.RoleStatus.valueOf(request.status().toUpperCase()));
        }
        roles.save(role);
        return toVo(role);
    }

    /**
     * 全量覆盖角色的权限码。
     */
    @Transactional
    public void savePermissions(String roleCode, List<String> permCodes) {
        if (SUPER_ADMIN.equals(roleCode)) {
            throw new BizException("平台管理员为内置只读角色，权限由铺底清单固定，不能在这里改");
        }
        SysRole role = roles.findByRoleCode(roleCode).orElseThrow(() -> new BizException("角色不存在"));
        if (role.getStatus() != Enums.RoleStatus.ENABLED) {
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

    private RoleVO toVo(SysRole role) {
        return new RoleVO(role.getRoleCode(), role.getRoleName(), role.getRoleType().name(),
                role.getStatus().name(), role.getRemark(), permCodes(role.getRoleCode()),
                userRoles.countByRoleCode(role.getRoleCode()));
    }

    private List<String> permCodes(String roleCode) {
        return rolePermissions.findByRoleCode(roleCode).stream()
                .map(SysRolePermission::getPermCode).distinct().toList();
    }
}
