package com.chaipay.approval.entity;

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
 * 审批工单：所有需要双人复核的动作都先落一张工单，审批通过再执行。
 * 工单自己就是状态机，不为每个业务表都加一套审批字段。
 */
@TableName("approval_ticket")
@Getter
@Setter
@NoArgsConstructor
public class ApprovalTicket {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 工单号。 */
    private String ticketNo;

    /** 业务类型，决定由哪个执行器处理。 */
    private Enums.ApprovalBizType bizType;

    /** 业务单号：暂扣号、商户号。 */
    private String bizNo;

    /** 标题，列表直接展示。 */
    private String title;

    /** 涉及金额（分），非资金类可为空。 */
    private Long amountMinor;

    /** 币种。 */
    private String currency;

    /** 申请原因。 */
    private String reason;

    /** 状态：待审批 / 已通过 / 已驳回 / 已撤回。 */
    private Enums.ApprovalStatus status = Enums.ApprovalStatus.WAIT_APPROVAL;

    /** 审批所需权限码，由业务类型决定，避免张冠李戴地批别人的单。 */
    private String approvePerm;

    /** 申请人。 */
    private String applicant;

    /** 审批人。 */
    private String approver;

    /** 审批意见或驳回原因。 */
    private String approveRemark;

    /** 审批时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime approvedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
