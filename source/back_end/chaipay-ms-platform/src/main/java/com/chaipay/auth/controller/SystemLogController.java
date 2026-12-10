package com.chaipay.auth.controller;

import com.chaipay.auth.service.LoginLogService;
import com.chaipay.auth.vo.AuthVo;
import com.chaipay.common.ApiResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system/login-logs")
public class SystemLogController {

    private final LoginLogService loginLogService;

    public SystemLogController(LoginLogService loginLogService) {
        this.loginLogService = loginLogService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('system:log:view')")
    public ApiResult<List<AuthVo.LoginLogVo>> list(@RequestParam(required = false) String username,
                                                   @RequestParam(required = false) String result) {
        return ApiResult.ok(loginLogService.list(username, result));
    }
}
