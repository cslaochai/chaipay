package com.chaipay.auth.repository;

import com.chaipay.auth.entity.SysLoginLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SysLoginLogRepository extends JpaRepository<SysLoginLog, Long> {

    List<SysLoginLog> findTop200ByOrderByLoggedAtDesc();
}
