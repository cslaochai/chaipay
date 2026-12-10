package com.chaipay.auth.controller;

import com.chaipay.auth.dto.ChangePasswordDTO;
import com.chaipay.auth.dto.LoginDTO;
import com.chaipay.auth.service.AuthService;
import com.chaipay.auth.service.CaptchaService;
import com.chaipay.auth.service.MenuService;
import com.chaipay.auth.vo.LoginVO;
import com.chaipay.auth.vo.MenuVO;
import com.chaipay.common.base.ApiResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/auth")
/**
 * 登录认证接口：验证码、登录、当前用户信息与菜单、登出、改密。
 */
public class AuthController {

    private final AuthService authService;
    private final CaptchaService captchaService;
    private final MenuService menuService;

    public AuthController(AuthService authService, CaptchaService captchaService, MenuService menuService) {
        this.authService = authService;
        this.captchaService = captchaService;
        this.menuService = menuService;
    }

    /**
     * @param reveal 演示开关：为 true 时一并返回验证码明文，供登录页自动填充
     */
    @GetMapping("/captcha")
    public ApiResult<CaptchaService.CaptchaView> captcha(
            @RequestParam(name = "reveal", defaultValue = "false") boolean reveal) {
        return ApiResult.ok(captchaService.create(reveal));
    }

    /**
     * 账号密码登录，校验验证码后签发 JWT。
     *
     * @param request 账号、密码与验证码
     * @param http    用于记录登录 IP
     * @return 令牌与用户信息
     */
    @PostMapping("/login")
    public ApiResult<LoginVO> login(@Valid @RequestBody LoginDTO request,
                                    HttpServletRequest servletRequest) {
        return ApiResult.ok(authService.login(request, clientIp(servletRequest),
                servletRequest.getHeader("User-Agent")));
    }

    /**
     * 当前登录用户信息，前端刷新页面时用来恢复会话。
     *
     * @return 用户信息与权限
     */
    @GetMapping("/info")
    public ApiResult<LoginVO> info() {
        return ApiResult.ok(authService.current());
    }

    /**
     * 当前用户可见的菜单树，按角色权限过滤。
     *
     * @return 菜单树
     */
    @GetMapping("/menus")
    public ApiResult<List<MenuVO>> menus() {
        Set<String> permissions = Set.copyOf(authService.currentPrincipal().getPermissions());
        return ApiResult.ok(menuService.treeFor(permissions));
    }

    /**
     * 登出：清理服务端会话缓存。
     *
     * @param servletRequest 用于取当前令牌
     * @return 空
     */
    @PostMapping("/logout")
    public ApiResult<Void> logout(HttpServletRequest servletRequest) {
        authService.logout(clientIp(servletRequest), servletRequest.getHeader("User-Agent"));
        return ApiResult.ok(null);
    }

    /**
     * 修改自己的密码，需校验原密码。
     *
     * @param request 原密码与新密码
     * @return 空
     */
    @PostMapping("/change-password")
    public ApiResult<Void> changePassword(@Valid @RequestBody ChangePasswordDTO request) {
        authService.changePassword(request);
        return ApiResult.ok(null);
    }

    /** 经过反向代理时取第一跳真实 IP，直接访问时取 remoteAddr。 */
    public static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
