package com.chaipay.auth.security;

import com.chaipay.auth.entity.SysUser;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 登录态主体。角色用于展示与审计，权限码用于 @PreAuthorize。
 */
public class LoginUser implements UserDetails {

    private final Long userId;
    private final String username;
    private final String passwordHash;
    private final String realName;
    private final String dept;
    private final String status;
    private final String subjectType;
    private final String subjectNo;
    private final List<String> roles;
    private final List<String> permissions;

    public LoginUser(SysUser user, List<String> roles, List<String> permissions) {
        this.userId = user.getId();
        this.username = user.getUsername();
        this.passwordHash = user.getPasswordHash();
        this.realName = user.getRealName();
        this.dept = user.getDept();
        this.status = user.getStatus().name();
        this.subjectType = user.getSubjectType() == null ? "" : user.getSubjectType().name();
        this.subjectNo = user.getSubjectNo() == null ? "" : user.getSubjectNo();
        this.roles = List.copyOf(roles);
        this.permissions = List.copyOf(permissions);
    }

    public Long getUserId() {
        return userId;
    }

    /** PLATFORM / MERCHANT / AGENT：运营台只对平台主体开放，商户与代理走各自的控制台 */
    public String getSubjectType() {
        return subjectType;
    }

    /** 归属主体号：商户账号是商户号，代理账号是代理号，平台账号为空 */
    public String getSubjectNo() {
        return subjectNo;
    }

    public String getRealName() {
        return realName;
    }

    public String getDept() {
        return dept;
    }

    public List<String> getRoles() {
        return roles;
    }

    public List<String> getPermissions() {
        return permissions;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        permissions.forEach(code -> authorities.add(new SimpleGrantedAuthority(code)));
        // 角色也挂成 ROLE_ 前缀，保留按角色判断的余地
        roles.forEach(code -> authorities.add(new SimpleGrantedAuthority("ROLE_" + code)));
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !"LOCKED".equals(status);
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return "ACTIVE".equals(status);
    }
}
