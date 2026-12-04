package com.corridor.chaipay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 异步通知投递任务。真实平台的通知是「至少一次」：失败要重试，商户要能承受重复。
 * 这张表就是重试队列，也是排查「钱到了但单没入账」时的第一现场。
 */
@Entity
@Table(name = "chaipay_notify_task", indexes = @Index(name = "idx_cp_task_state", columnList = "state,next_retry_at"))
@Getter
@Setter
@NoArgsConstructor
public class ChaipayNotifyTask {

    public static final String PENDING = "PENDING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "trade_no", nullable = false, length = 64)
    private String tradeNo;

    @Column(nullable = false)
    private int attempt = 0;

    @Column(nullable = false, length = 12)
    private String state = PENDING;

    @Lob
    @Column(name = "payload", nullable = false)
    private String payload;

    @Column(name = "last_response", length = 500)
    private String lastResponse;

    @Column(name = "next_retry_at", nullable = false)
    private LocalDateTime nextRetryAt = LocalDateTime.now();

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
