package com.chaipay.platform.channelnotify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 入站回调流水：银行主动推过来的每一条事件都先落这里，再做业务分发。
 *
 * <p>先落库再处理的理由很实际：分发失败时如果只有日志，事后无法重放；
 * 有了这条记录，eventId 唯一键天然做成幂等表，重复推送直接返回成功。
 */
@TableName("channel_notify_log")
@Getter
@Setter
@NoArgsConstructor
public class ChannelNotifyLog {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 事件号，幂等键。 */
    private String eventId;

    /** 事件类型，如 CHARGEBACK.RAISED。 */
    private String eventType;

    /** 业务单号，如拒付单号、出款单号。 */
    private String bizNo;

    /** 来源机构，固定 CHAIBANK。 */
    private String source;

    /** 原始报文，排查时按原文重放。 */
    private String payload;

    /** 处理结果：RECEIVED / HANDLED / IGNORED / FAILED。 */
    private String status;

    /** 失败原因。 */
    private String errorMsg;

    /** 收到时间。 */
    private LocalDateTime createdAt;
}
