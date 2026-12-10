package com.chaipay.auth.entity;

import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "sys_login_log",
        uniqueConstraints = @UniqueConstraint(name = "uk_sys_login_log_no", columnNames = "log_no"),
        indexes = @Index(name = "idx_sys_login_log_user", columnList = "username"))
/**
 * 登录日志：每次登录尝试一条记录，含账号、IP、结果与失败原因，用于安全审计。
 */
@Getter
@Setter
@NoArgsConstructor
public class SysLoginLog {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "log_no", nullable = false, length = 40)
    private String logNo;

    @Column(nullable = false, length = 40)
    private String username;

    @Column(length = 64)
    private String ip;

    @Column(name = "user_agent", length = 200)
    private String userAgent;

    /** SUCCESS / FAIL */
    @Column(nullable = false, length = 16)
    private String result;

    @Column(length = 200)
    private String message;

    @Column(name = "logged_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime loggedAt;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
