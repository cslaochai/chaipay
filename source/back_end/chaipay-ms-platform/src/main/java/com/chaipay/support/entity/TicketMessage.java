package com.chaipay.support.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 工单消息：一次回复一条，按时间正序排就是完整对话。
 */
@TableName("ticket_message")
@Getter
@Setter
@NoArgsConstructor
public class TicketMessage {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 消息号。 */
    private String messageNo;

    /** 工单号。 */
    private String ticketNo;

    /** 发送人账号。 */
    private String sender;

    /** 内容。 */
    private String content;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime sentAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
