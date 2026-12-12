package com.chaipay.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@TableName("sys_login_log")
/**
 * 登录日志：每次登录尝试一条记录，含账号、IP、结果与失败原因，用于安全审计。
 */
@Getter
@Setter
@NoArgsConstructor
public class SysLoginLog {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("log_no")
    private String logNo;

    private String username;

    private String ip;

    @TableField("user_agent")
    private String userAgent;

    /** SUCCESS / FAIL */
    private String result;

    private String message;

    @TableField("logged_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime loggedAt;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
