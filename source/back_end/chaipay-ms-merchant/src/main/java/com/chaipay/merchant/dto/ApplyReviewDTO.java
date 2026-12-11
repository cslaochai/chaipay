package com.chaipay.merchant.dto;

/**
 * 进件审核表单。通过时要一并给定商户的开通口径：结算币种、费率与风险等级。
 *
 * @param result             结论：PASS / REJECT / RETURN
 * @param remark             审核意见，驳回与补件必填
 * @param settlementCurrency 结算币种，通过时必填
 * @param feeRateBps         手续费万分比
 * @param fixedFeeMinor      固定手续费，最小单位
 * @param riskLevel          风控等级：LOW / NORMAL / HIGH
 */
public record ApplyReviewDTO(String result, String remark, String settlementCurrency,
                             Integer feeRateBps, Long fixedFeeMinor, String riskLevel) {
}
