package com.chaipay.auth.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.auth.dto.UserUpsertDTO;
import com.chaipay.auth.entity.SysRole;
import com.chaipay.auth.entity.SysUser;
import com.chaipay.auth.entity.SysUserRole;
import com.chaipay.auth.repository.SysRoleRepository;
import com.chaipay.auth.repository.SysUserRepository;
import com.chaipay.auth.repository.SysUserRoleRepository;
import com.chaipay.auth.vo.UserVO;
import com.chaipay.common.exception.BizException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
/**
 * 用户管理服务：用户的增改、启停、重置密码，并在写用户时同步重建角色关联。
 */

@Service
public class UserAdminService {

    private static final Set<String> STATUS = Set.of("ACTIVE", "LOCKED", "DISABLED");

    private final SysUserRepository users;
    private final SysUserRoleRepository userRoles;
    private final SysRoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    public UserAdminService(SysUserRepository users, SysUserRoleRepository userRoles, SysRoleRepository roles,
                            PasswordEncoder passwordEncoder, AuthService authService) {
        this.users = users;
        this.userRoles = userRoles;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
    }

    /**
     * 用户列表，支持关键词模糊搜索。
     */
    public List<UserVO> list(String keyword) {
        String key = keyword == null ? "" : keyword.trim().toLowerCase();
        return users.findAllByOrderByCreatedAtDesc().stream()
                .filter(u -> key.isEmpty()
                        || u.getUsername().toLowerCase().contains(key)
                        || u.getRealName().toLowerCase().contains(key))
                .map(u -> authService.toUserVo(u, roleCodes(u.getId())))
                .toList();
    }

    /**
     * 新增用户：加密口令并绑定角色。
     */
    @Transactional
    public UserVO create(UserUpsertDTO request) {
        if (users.existsByUsername(request.username())) {
            throw new BizException("登录名已存在");
        }
        if (request.password() == null || request.password().length() < 8) {
            throw new BizException("初始密码至少 8 位");
        }
        List<String> roleCodes = validateRoles(request.roleCodes());
        validateStatus(request.status());

        SysUser user = new SysUser();
        user.setUsername(request.username());
        user.setRealName(request.realName());
        user.setMobile(request.mobile());
        user.setDept(request.dept());
        user.setStatus(request.status() == null
                ? Enums.UserStatus.ACTIVE : Enums.UserStatus.valueOf(request.status().toUpperCase()));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setPasswordUpdatedAt(LocalDateTime.now());
        user.setCreatedAt(LocalDateTime.now());
        users.save(user);
        replaceRoles(user.getId(), roleCodes);
        return authService.toUserVo(user, roleCodes);
    }

    /**
     * 修改用户资料与角色绑定。
     */
    @Transactional
    public UserVO update(Long id, UserUpsertDTO request) {
        SysUser user = users.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        boolean self = user.getUsername().equals(authService.currentPrincipal().getUsername());
        if (self && request.status() != null && !"ACTIVE".equals(request.status())) {
            throw new BizException("不能停用自己的账号");
        }
        if (self && request.roleCodes() != null && !request.roleCodes().isEmpty()
                && !request.roleCodes().containsAll(roleCodes(id))) {
            throw new BizException("不能修改自己的角色");
        }
        validateStatus(request.status());
        user.setRealName(request.realName());
        user.setMobile(request.mobile());
        user.setDept(request.dept());
        if (request.status() != null) {
            user.setStatus(Enums.UserStatus.valueOf(request.status().toUpperCase()));
        }
        user.setUpdatedAt(LocalDateTime.now());
        users.save(user);

        List<String> roleCodes = request.roleCodes() == null || request.roleCodes().isEmpty()
                ? roleCodes(id) : validateRoles(request.roleCodes());
        if (!self) {
            replaceRoles(id, roleCodes);
        }
        return authService.toUserVo(user, roleCodes);
    }

    /**
     * 启用或停用用户。
     */
    @Transactional
    public void updateStatus(Long id, String status) {
        validateStatus(status);
        SysUser user = users.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (user.getUsername().equals(authService.currentPrincipal().getUsername())) {
            throw new BizException("不能修改自己的账号状态");
        }
        if ("DISABLED".equals(status) && roleCodes(id).contains("10001")
                && userRoles.countByRoleCode("10001") <= 1) {
            throw new BizException("至少保留一个可用的平台管理员账号");
        }
        user.setStatus(Enums.UserStatus.valueOf(status.toUpperCase()));
        user.setUpdatedAt(LocalDateTime.now());
        users.save(user);
    }

    /**
     * 重置用户密码。
     */
    @Transactional
    public void resetPassword(Long id, String password) {
        SysUser user = users.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setPasswordUpdatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        users.save(user);
    }

    private List<String> validateRoles(List<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            throw new BizException("至少选择一个角色");
        }
        List<String> distinct = roleCodes.stream().distinct().toList();
        Set<String> exists = roles.findAllByOrderByRoleCodeAsc().stream()
                .filter(r -> r.getStatus() == Enums.RoleStatus.ENABLED)
                .map(SysRole::getRoleCode)
                .collect(Collectors.toSet());
        for (String code : distinct) {
            if (!exists.contains(code)) {
                throw new BizException("角色不存在或已停用：" + code);
            }
        }
        return distinct;
    }

    private void validateStatus(String status) {
        if (status != null && !STATUS.contains(status)) {
            throw new BizException("账号状态不合法");
        }
    }

    private List<String> roleCodes(Long userId) {
        return userRoles.findByUserId(userId).stream().map(SysUserRole::getRoleCode).distinct().toList();
    }

    private void replaceRoles(Long userId, List<String> roleCodes) {
        userRoles.deleteByUserId(userId);
        for (String code : roleCodes) {
            SysUserRole link = new SysUserRole();
            link.setUserId(userId);
            link.setRoleCode(code);
            userRoles.save(link);
        }
    }
}
