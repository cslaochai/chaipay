package com.chaipay.outbox;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 事务性外盒：状态变更和事件写入同一个本地事务，
 * 再由轮询器投递。避免「库改了、消息没发」这种最常见的丢事件。
 */
@TableName("outbox_event")
@Getter
@Setter
@NoArgsConstructor
public class OutboxEvent {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("event_id")
    private String eventId;

    private String eventType;

    private String refNo;

    /** 事件报文体，库里为 LONGTEXT，按整条 JSON 存。 */
    private String payload;

    private Enums.OutboxStatus status = Enums.OutboxStatus.PENDING;

    private int retryCount = 0;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime sentAt;
}
