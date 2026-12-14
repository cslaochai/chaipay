package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 差错工单回复：差错处理不是一个人的事，渠道、财务、技术要在同一条工单上对话。
 *
 * <p>工单号沿用对账记录号（reconId），不再另起一套编号，
 * 否则同一个差错会有两个号，查起来要来回跳。
 */
@TableName("recon_case_reply")
@Getter
@Setter
@NoArgsConstructor
public class ReconCaseReply {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 回复号。 */
    private String replyNo;

    /** 工单号，取对账记录号。 */
    private String caseNo;

    /** 回复内容。 */
    private String content;

    /** 回复人。 */
    private String operator;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime repliedAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}