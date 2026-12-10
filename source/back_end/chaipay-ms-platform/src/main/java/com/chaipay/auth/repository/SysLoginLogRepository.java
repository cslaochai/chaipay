package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysLoginLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
/**
 * 登录日志仓储：按账号与结果筛选，倒序取最近记录。
 */

public interface SysLoginLogRepository extends JpaRepository<SysLoginLog, Long> {

    List<SysLoginLog> findTop200ByOrderByLoggedAtDesc();
}
