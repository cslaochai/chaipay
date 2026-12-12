package com.chaipay.payment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 风控事件：只记录「升验」与「拒绝」两类命中，放行不落库，避免表被正常交易淹没。
 */
@TableName("risk_event")
@Getter
@Setter
@NoArgsConstructor
public class RiskEvent {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String merchantNo;

    private String intentNo;

    private Enums.RiskDecision decision;

    private String reason;

    /** 风险分数，越大越危险，用于排序与阈值调优。 */
    private int score;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
