package com.chaipay.open.wallet.trade.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "trade_no", nullable = false, length = 64)
    private String tradeNo;

    @Column(nullable = false)
    private int attempt = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.ChaipayNotifyStatus state = Enums.ChaipayNotifyStatus.PENDING;

    /**
     * 通知报文整条 JSON，含 RSA2 签名（光签名就 300+ 字节）。
     * 必须显式 LONGTEXT：带上 @Lob 却没写列类型时，Hibernate 在 MySQL 上会落成 tinytext(255)，
     * 付款成功写通知任务那一步就 Data too long，钱收了、单没入账、还报「系统异常」。
     */
    @Lob
    @Column(name = "payload", nullable = false, columnDefinition = "LONGTEXT")
    private String payload;

    @Column(name = "last_response", length = 500)
    private String lastResponse;

    @Column(name = "next_retry_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime nextRetryAt = LocalDateTime.now();

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
