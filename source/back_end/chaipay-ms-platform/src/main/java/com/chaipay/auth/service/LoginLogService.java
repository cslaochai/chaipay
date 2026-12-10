package com.chaipay.auth.service;

import com.chaipay.auth.repository.SysLoginLogRepository;
import com.chaipay.auth.vo.AuthVo;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class LoginLogService {

    private final SysLoginLogRepository loginLogs;

    public LoginLogService(SysLoginLogRepository loginLogs) {
        this.loginLogs = loginLogs;
    }

    public List<AuthVo.LoginLogVo> list(String username, String result) {
        String userKey = username == null ? "" : username.trim().toLowerCase();
        return loginLogs.findTop200ByOrderByLoggedAtDesc().stream()
                .filter(l -> userKey.isEmpty() || l.getUsername().toLowerCase().contains(userKey))
                .filter(l -> result == null || result.isBlank() || result.equals(l.getResult()))
                .map(l -> new AuthVo.LoginLogVo(l.getId(), l.getLogNo(), l.getUsername(), l.getIp(),
                        l.getUserAgent(), l.getResult(), l.getMessage(), l.getLoggedAt()))
                .toList();
    }
}
