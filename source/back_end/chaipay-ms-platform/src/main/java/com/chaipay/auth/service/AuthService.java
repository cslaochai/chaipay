package com.chaipay.auth.service;

import com.chaipay.auth.dto.ChangePasswordDTO;
import com.chaipay.auth.dto.LoginDTO;
import com.chaipay.auth.entity.SysLoginLog;
import com.chaipay.auth.entity.SysRole;
import com.chaipay.auth.entity.SysUser;
import com.chaipay.auth.repository.SysLoginLogRepository;
import com.chaipay.auth.repository.SysRoleRepository;
import com.chaipay.auth.repository.SysUserRepository;
import com.chaipay.auth.repository.SysUserRoleRepository;
import com.chaipay.auth.security.JwtUtils;
import com.chaipay.auth.security.LoginUser;
import com.chaipay.auth.seed.AuthSeedData;
import com.chaipay.auth.vo.LoginVO;
import com.chaipay.auth.vo.UserVO;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
/**
 * 认证服务：校验账号密码与验证码、签发 JWT，并提供当前用户信息与改密。
 */

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final CaptchaService captchaService;
    private final AuthenticationManager authenticationManager;
    private final JwtUtils jwtUtils;
    private final PasswordEncoder passwordEncoder;
    private final SysUserRepository users;
    private final SysUserRoleRepository userRoles;
    private final SysRoleRepository roles;
    private final SysLoginLogRepository loginLogs;

    /** 体验账号一键登录开关：演示环境放开，生产置 false */
    @org.springframework.beans.factory.annotation.Value("${chaipay.auth.demo-login:true}")
    private boolean demoLoginEnabled;

    public AuthService(CaptchaService captchaService, AuthenticationManager authenticationManager,
                       JwtUtils jwtUtils, PasswordEncoder passwordEncoder, SysUserRepository users,
                       SysUserRoleRepository userRoles, SysRoleRepository roles, SysLoginLogRepository loginLogs) {
        this.captchaService = captchaService;
        this.authenticationManager = authenticationManager;
        this.jwtUtils = jwtUtils;
        this.passwordEncoder = passwordEncoder;
        this.users = users;
        this.userRoles = userRoles;
        this.roles = roles;
        this.loginLogs = loginLogs;
    }

    /**
     * 登录：校验验证码与口令，签发令牌并记登录日志。
     */
    @Transactional
    public LoginVO login(LoginDTO request, String ip, String userAgent) {
        if (Boolean.TRUE.equals(request.demo()) && demoLoginEnabled
                && AuthSeedData.DEMO_USERNAMES.contains(request.username())) {
            // 体验账号一键登录：只跳过图形验证码，口令仍由 AuthenticationManager 校验
            log.info("demo login user={} ip={}", request.username(), ip);
        } else {
            if (request.captchaId() == null || request.captchaCode() == null) {
                throw new BizException(HttpStatus.BAD_REQUEST, "请输入验证码");
            }
            captchaService.verify(request.captchaId(), request.captchaCode());
        }

        LoginUser principal;
        try {
            principal = (LoginUser) authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username(), request.password())).getPrincipal();
        } catch (AuthenticationException ex) {
            record(request.username(), ip, userAgent, false, "认证失败：" + ex.getMessage());
            throw new BizException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }

        SysUser user = users.findByUsername(principal.getUsername())
                .orElseThrow(() -> new BizException(HttpStatus.UNAUTHORIZED, "账号不存在"));
        if (user.getStatus() != Enums.UserStatus.ACTIVE) {
            record(user.getUsername(), ip, userAgent, false, "账号状态：" + user.getStatus());
            throw new BizException(HttpStatus.FORBIDDEN, "账号已停用或锁定，请联系管理员");
        }
        if (principal.getRoles().isEmpty()) {
            record(user.getUsername(), ip, userAgent, false, "未分配角色");
            throw new BizException(HttpStatus.FORBIDDEN, "当前账号未分配任何角色");
        }

        String token = jwtUtils.generate(user, principal.getRoles());
        user.setLastLoginAt(LocalDateTime.now());
        user.setLastLoginIp(ip);
        user.setLoginCount(user.getLoginCount() + 1);
        users.save(user);

        record(user.getUsername(), ip, userAgent, true, "登录成功");
        log.info("login ok user={} ip={} roles={}", user.getUsername(), ip, principal.getRoles());

        return new LoginVO(token, jwtUtils.expireHours() * 3600, toUserVo(user, principal.getRoles()),
                principal.getRoles(), principal.getPermissions());
    }

    /**
     * 当前登录用户信息与权限集合。
     */
    public LoginVO current() {
        LoginUser principal = currentPrincipal();
        SysUser user = users.findByUsername(principal.getUsername())
                .orElseThrow(() -> new BizException(HttpStatus.UNAUTHORIZED, "登录已失效"));
        return new LoginVO(null, 0, toUserVo(user, principal.getRoles()),
                principal.getRoles(), principal.getPermissions());
    }

    /**
     * 修改密码，需校验原密码。
     */
    @Transactional
    public void changePassword(ChangePasswordDTO request) {
        LoginUser principal = currentPrincipal();
        SysUser user = users.findByUsername(principal.getUsername())
                .orElseThrow(() -> new BizException(HttpStatus.UNAUTHORIZED, "登录已失效"));
        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new BizException("原密码不正确");
        }
        if (request.oldPassword().equals(request.newPassword())) {
            throw new BizException("新密码不能与原密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordUpdatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        users.save(user);
        record(user.getUsername(), "-", "-", true, "修改密码");
    }

    /**
     * 登出：记一条登出日志。
     */
    public void logout(String ip, String userAgent) {
        LoginUser principal = currentPrincipal();
        record(principal.getUsername(), ip, userAgent, true, "退出登录");
    }

    /**
     * 取当前登录主体，未登录抛 401。
     */
    public LoginUser currentPrincipal() {
        Object principal = SecurityContextHolder.getContext().getAuthentication() == null
                ? null : SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof LoginUser loginUser) {
            return loginUser;
        }
        throw new BizException(HttpStatus.UNAUTHORIZED, "未登录");
    }

    /**
     * 用户实体转 VO，附带角色编码。
     */
    public UserVO toUserVo(SysUser user, List<String> roleCodes) {
        Map<String, String> names = roles.findAllByOrderByRoleCodeAsc().stream()
                .collect(Collectors.toMap(SysRole::getRoleCode, SysRole::getRoleName, (a, b) -> a));
        List<String> roleNames = roleCodes.stream()
                .map(code -> names.getOrDefault(code, code))
                .toList();
        return new UserVO(user.getId(), user.getUsername(), user.getRealName(), user.getMobile(),
                user.getDept(), user.getSubjectType().name(), user.getSubjectNo(),
                user.getStatus().name(), roleCodes, roleNames, user.getLastLoginAt(),
                user.getLastLoginIp(), user.getLoginCount(), user.getCreatedAt());
    }

    private void record(String username, String ip, String userAgent, boolean success, String message) {
        SysLoginLog entity = new SysLoginLog();
        entity.setLogNo(IdGen.next("LOG"));
        entity.setUsername(username == null ? "-" : username);
        entity.setIp(ip);
        entity.setUserAgent(truncate(userAgent, 200));
        entity.setResult(success ? "SUCCESS" : "FAIL");
        entity.setMessage(truncate(message, 200));
        entity.setLoggedAt(LocalDateTime.now());
        loginLogs.save(entity);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
