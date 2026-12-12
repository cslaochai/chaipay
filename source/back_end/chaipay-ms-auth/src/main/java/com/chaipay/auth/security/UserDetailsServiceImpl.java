package com.chaipay.auth.security;

import com.chaipay.auth.entity.SysPermission;
import com.chaipay.auth.entity.SysRolePermission;
import com.chaipay.auth.entity.SysUser;
import com.chaipay.auth.entity.SysUserRole;
import com.chaipay.auth.repository.SysPermissionRepository;
import com.chaipay.auth.repository.SysRolePermissionRepository;
import com.chaipay.auth.repository.SysUserRepository;
import com.chaipay.auth.repository.SysUserRoleRepository;
import com.chaipay.auth.seed.AuthSeedData;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
/**
 * Spring Security 用户加载：按账号取用户与角色权限，装配成 LoginUser 交给框架做口令校验。
 */

@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final SysUserRepository users;
    private final SysUserRoleRepository userRoles;
    private final SysRolePermissionRepository rolePermissions;
    private final SysPermissionRepository permissions;

    /** 体验账号权限全通开关：默认关闭，按 sys_role_permission 的角色授权装配；仅演示时可置 true */
    @Value("${chaipay.auth.demo-full-access:false}")
    private boolean demoFullAccess;

    public UserDetailsServiceImpl(SysUserRepository users, SysUserRoleRepository userRoles,
                                  SysRolePermissionRepository rolePermissions,
                                  SysPermissionRepository permissions) {
        this.users = users;
        this.userRoles = userRoles;
        this.rolePermissions = rolePermissions;
        this.permissions = permissions;
    }

    /**
     * 登录时按账号加载用户与权限，交给 Spring Security 校验口令。
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        SysUser user = users.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("用户名或密码错误"));
        return build(user);
    }

    /**
     * 把用户实体与角色权限装配成 LoginUser。
     */
    public LoginUser build(SysUser user) {
        List<String> roleCodes = userRoles.findByUserId(user.getId()).stream()
                .map(SysUserRole::getRoleCode)
                .distinct()
                .toList();
        List<String> perms = resolvePermissions(user, roleCodes);
        return new LoginUser(user, roleCodes, perms);
    }

    private List<String> resolvePermissions(SysUser user, List<String> roleCodes) {
        // 全量放开只给平台侧体验账号；商户账号必须走自己的角色权限，避免看到运营台能力
        boolean merchantSubject = user.getSubjectType() != null && "MERCHANT".equals(user.getSubjectType().name());
        if (demoFullAccess && !merchantSubject && AuthSeedData.DEMO_USERNAMES.contains(user.getUsername())) {
            return permissions.findAllByOrderBySortNoAsc().stream()
                    .map(SysPermission::getPermCode)
                    .distinct()
                    .toList();
        }
        return roleCodes.isEmpty() ? List.of()
                : rolePermissions.findByRoleCodeIn(roleCodes).stream()
                .map(SysRolePermission::getPermCode)
                .distinct()
                .toList();
    }
}
