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
}
