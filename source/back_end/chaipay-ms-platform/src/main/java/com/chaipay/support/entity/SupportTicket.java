package com.chaipay.support.entity;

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
 * 客服工单：商户报结算差错、交易异常、技术故障或合规问题，都从这里进。
 * 消息正文在 ticket_message，这张表只放工单头，列表查询不用扫全部对话。
 */
@TableName("support_ticket")
@Getter
@Setter
@NoArgsConstructor
public class SupportTicket {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 工单号。 */
    private String ticketNo;

    /** 商户号，可空（平台内部事务可不挂商户）。 */
    private String merchantNo;

    /** 分类：SETTLE / TRADE / TECH / COMPLIANCE。 */
    private Enums.TicketCategory category = Enums.TicketCategory.TRADE;

    /** 标题。 */
    private String title;

    /** 优先级：P1 / P2 / P3。 */
    private Enums.TicketPriority priority = Enums.TicketPriority.P2;

    /** 状态：OPEN / PROCESSING / RESOLVED / CLOSED。 */
    private Enums.TicketStatus status = Enums.TicketStatus.OPEN;

    /** 处理人，受理时写入。 */
    private String assignee;

    /** 摘要：最后一条消息的前 200 字，列表直接展示。 */
    private String summary;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime resolvedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime closedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();
}
