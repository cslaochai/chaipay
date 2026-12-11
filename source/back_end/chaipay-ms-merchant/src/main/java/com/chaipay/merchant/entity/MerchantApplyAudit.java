package com.chaipay.merchant.entity;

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
 * 进件审核记录：一张申请单可以有多条，补件后再审就有第二条，审批轨迹不能覆盖。
 */
@TableName("merchant_apply_audit")
@Getter
@Setter
@NoArgsConstructor
public class MerchantApplyAudit {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 申请号。 */
    private String applyNo;

    /** 审核人。 */
    private String auditor;

    /** 层级：FIRST 初审 / SECOND 复核 / RISK 风控。 */
    private Enums.AuditLevel auditLevel = Enums.AuditLevel.FIRST;

    /** 结论：PASS / REJECT / RETURN。 */
    private Enums.AuditResult result;

    /** 审核意见。 */
    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime auditedAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
