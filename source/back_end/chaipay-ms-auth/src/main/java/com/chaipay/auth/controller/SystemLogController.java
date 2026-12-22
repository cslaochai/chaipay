package com.chaipay.auth.controller;

import com.chaipay.auth.service.LoginLogService;
import com.chaipay.auth.vo.LoginLogVO;
import com.chaipay.common.base.ApiResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system/login-logs")
/**
 * 登录日志接口：查谁在什么时候、从哪个 IP 登录成功或失败。
 */
public class SystemLogController {

    private final LoginLogService loginLogService;

    public SystemLogController(LoginLogService loginLogService) {
        this.loginLogService = loginLogService;
    }

    /**
     * 登录日志列表，可按账号与登录结果筛选。
     *
     * @param username 账号，可空
     * @param result   登录结果（SUCCESS / FAIL），可空
     * @return 日志列表
     */
    @GetMapping
    @PreAuthorize("hasAuthority('system:log:view')")
    public ApiResult<List<LoginLogVO>> list(@RequestParam(required = false) String username,
                                            @RequestParam(required = false) String result) {
        return ApiResult.ok(loginLogService.list(username, result));
    }

    /**
     * 登录日志分页：服务端切页，total 是库里符合条件的总条数。
     *
     * @param username 账号，可空
     * @param result   登录结果（SUCCESS / FAIL），可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('system:log:view')")
    public ApiResult<com.chaipay.common.base.PageResult<LoginLogVO>> page(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String result,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(loginLogService.page(username, result, pageNum, pageSize));
    }
}
