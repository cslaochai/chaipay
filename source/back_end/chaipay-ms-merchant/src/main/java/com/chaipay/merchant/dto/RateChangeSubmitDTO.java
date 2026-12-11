package com.chaipay.merchant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 费率变更申请入参。费率与固定手续费必须一起提交，避免只改一半对不上账。
 *
 * @param feeRateBps    调整后费率（万分比），0~10000
 * @param fixedFeeMinor 调整后固定手续费（结算币种最小单位）
 * @param reason        变更原因，审核依据
 */
public record RateChangeSubmitDTO(
        @Min(value = 0, message = "费率不能小于 0")
        @Max(value = 10000, message = "费率不能超过 10000 bps（100%）") int feeRateBps,
        @Min(value = 0, message = "固定手续费不能小于 0") long fixedFeeMinor,
        @NotBlank(message = "请填写变更原因")
        @Size(min = 5, max = 300, message = "变更原因需 5~300 字") String reason) {
}