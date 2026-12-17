package com.chaipay.approval.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 审批结论：通过可留空意见，驳回归属原因必填。
 */
public record ApprovalDecisionDTO(
        @NotBlank(message = "审批意见不能为空")
        String remark) {
}
