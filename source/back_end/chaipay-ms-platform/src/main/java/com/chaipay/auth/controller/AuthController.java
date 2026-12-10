package com.chaipay.auth.controller;

import com.chaipay.auth.dto.AuthDtos;
import com.chaipay.auth.service.AuthService;
import com.chaipay.auth.service.CaptchaService;
import com.chaipay.auth.service.MenuService;
import com.chaipay.auth.vo.AuthVo;
import com.chaipay.common.ApiResult;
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

    @PostMapping("/login")
    public ApiResult<AuthVo.LoginVo> login(@Valid @RequestBody AuthDtos.LoginRequest request,
                                           HttpServletRequest servletRequest) {
        return ApiResult.ok(authService.login(request, clientIp(servletRequest),
                servletRequest.getHeader("User-Agent")));
    }

    @GetMapping("/info")
    public ApiResult<AuthVo.LoginVo> info() {
        return ApiResult.ok(authService.current());
    }

    @GetMapping("/menus")
    public ApiResult<List<AuthVo.MenuVo>> menus() {
        Set<String> permissions = Set.copyOf(authService.currentPrincipal().getPermissions());
        return ApiResult.ok(menuService.treeFor(permissions));
    }

    @PostMapping("/logout")
    public ApiResult<Void> logout(HttpServletRequest servletRequest) {
        authService.logout(clientIp(servletRequest), servletRequest.getHeader("User-Agent"));
        return ApiResult.ok(null);
    }

    @PostMapping("/change-password")
    public ApiResult<Void> changePassword(@Valid @RequestBody AuthDtos.ChangePasswordRequest request) {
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
