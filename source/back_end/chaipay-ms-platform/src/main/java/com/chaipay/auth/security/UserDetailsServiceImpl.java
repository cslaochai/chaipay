package com.chaipay.auth.security;

import com.chaipay.auth.entity.SysRolePermission;
import com.chaipay.auth.entity.SysUser;
import com.chaipay.auth.entity.SysUserRole;
import com.chaipay.auth.repository.SysRolePermissionRepository;
import com.chaipay.auth.repository.SysUserRepository;
import com.chaipay.auth.repository.SysUserRoleRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final SysUserRepository users;
    private final SysUserRoleRepository userRoles;
    private final SysRolePermissionRepository rolePermissions;

    public UserDetailsServiceImpl(SysUserRepository users, SysUserRoleRepository userRoles,
                                  SysRolePermissionRepository rolePermissions) {
        this.users = users;
        this.userRoles = userRoles;
        this.rolePermissions = rolePermissions;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        SysUser user = users.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("用户名或密码错误"));
        return build(user);
    }

    public LoginUser build(SysUser user) {
        List<String> roleCodes = userRoles.findByUserId(user.getId()).stream()
                .map(SysUserRole::getRoleCode)
                .distinct()
                .toList();
        List<String> permissions = roleCodes.isEmpty() ? List.of()
                : rolePermissions.findByRoleCodeIn(roleCodes).stream()
                .map(SysRolePermission::getPermCode)
                .distinct()
                .toList();
        return new LoginUser(user, roleCodes, permissions);
    }
}
