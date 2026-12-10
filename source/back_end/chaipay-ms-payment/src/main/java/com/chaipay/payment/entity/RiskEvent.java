package com.chaipay.payment.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 风控事件：只记录「升验」与「拒绝」两类命中，放行不落库，避免表被正常交易淹没。
 */
@Entity
@Table(name = "risk_event")
@Getter
@Setter
@NoArgsConstructor
public class RiskEvent {

    @Id
    @SnowflakeId
    private Long id;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    @Column(length = 40)
    private String intentNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.RiskDecision decision;

    @Column(nullable = false, length = 200)
    private String reason;

    /** 风险分数，越大越危险，用于排序与阈值调优。 */
    @Column(nullable = false)
    private int score;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
