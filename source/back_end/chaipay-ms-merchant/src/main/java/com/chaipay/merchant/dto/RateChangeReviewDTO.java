package com.chaipay.merchant.dto;

import jakarta.validation.constraints.Size;

/**
 * 费率变更审核入参。
 *
 * @param remark 审核意见，驳回时建议写明原因
 */
public record RateChangeReviewDTO(
        @Size(max = 300, message = "审核意见不能超过 300 字") String remark) {
}