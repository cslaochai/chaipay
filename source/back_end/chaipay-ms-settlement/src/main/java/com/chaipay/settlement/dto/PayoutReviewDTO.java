package com.chaipay.settlement.dto;

import jakarta.validation.constraints.Size;

/**
 * 出款复核入参。
 *
 * @param remark 复核意见，退回时作为退回原因展示给发起人
 */
public record PayoutReviewDTO(
        @Size(max = 300, message = "复核意见不能超过 300 字") String remark) {
}