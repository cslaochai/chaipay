package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 出款审批记录：一笔出款单一条链路，APPLY 是财务提交复核，PASS/REJECT 是复核岗的结论。
 * 只追加不修改，审计要能倒着推出「谁在什么时候提交、谁批的、批的时候说了什么」。
 */
@TableName("payout_approval")
@Getter
@Setter
@NoArgsConstructor
public class PayoutApproval {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 审批号。 */
    @TableField("approval_no")
    private String approvalNo;

    /** 出款单号。 */
    @TableField("payout_no")
    private String payoutNo;

    /** 审批级次：1 提交、2 复核。 */
    @TableField("level_no")
    private int levelNo;

    /** 操作人（提交人 / 复核人）。 */
    private String approver;

    /** 结果：APPLY 提交、PASS 通过、REJECT 退回。 */
    private String result;

    /** 审批意见或退回原因。 */
    private String remark;

    /** 操作时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("approved_at")
    private LocalDateTime approvedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}