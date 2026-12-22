package com.chaipay.auth.service;

import com.chaipay.auth.repository.SysLoginLogRepository;
import com.chaipay.auth.vo.LoginLogVO;
import org.springframework.stereotype.Service;

import java.util.List;
/**
 * 登录日志服务：登录成功 / 失败时落库，并提供查询。
 */

@Service
public class LoginLogService {

    private final SysLoginLogRepository loginLogs;

    public LoginLogService(SysLoginLogRepository loginLogs) {
        this.loginLogs = loginLogs;
    }

    /**
     * 登录日志列表，可按账号与结果筛选。
     */
    public List<LoginLogVO> list(String username, String result) {
        String userKey = username == null ? "" : username.trim().toLowerCase();
        return loginLogs.findTop200ByOrderByLoggedAtDesc().stream()
                .filter(l -> userKey.isEmpty() || l.getUsername().toLowerCase().contains(userKey))
                .filter(l -> result == null || result.isBlank() || result.equals(l.getResult()))
                .map(l -> new LoginLogVO(l.getId(), l.getLogNo(), l.getUsername(), l.getIp(),
                        l.getUserAgent(), l.getResult(), l.getMessage(), l.getLoggedAt()))
                .toList();
    }

    /**
     * 登录日志分页：不再固定截 200 条。
     *
     * @param username 账号关键字，可空
     * @param result   登录结果，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<LoginLogVO> page(String username, String result,
                                                               int pageNum, int pageSize) {
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<com.chaipay.auth.entity.SysLoginLog> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(loginLogs.page(username, result, page), l ->
                new LoginLogVO(l.getId(), l.getLogNo(), l.getUsername(), l.getIp(),
                        l.getUserAgent(), l.getResult(), l.getMessage(), l.getLoggedAt()));
    }
}
