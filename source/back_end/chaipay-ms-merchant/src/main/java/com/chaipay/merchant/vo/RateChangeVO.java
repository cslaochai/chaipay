package com.chaipay.merchant.vo;

import com.chaipay.merchant.entity.MerchantRateChange;

import java.time.LocalDateTime;

/**
 * 费率变更申请出参。审核列表要展示商户名称，这里把名称一并带出去，前端不用再查一次。
 *
 * @param changeNo           变更单号
 * @param merchantNo         商户号
 * @param merchantName       商户名称
 * @param currency           商户结算币种，固定手续费按这个币种的最小单位展示
 * @param beforeRateBps      调整前费率（万分比）
 * @param afterRateBps       调整后费率（万分比）
 * @param beforeFixedFeeMinor 调整前固定手续费
 * @param afterFixedFeeMinor  调整后固定手续费
 * @param reason             变更原因
 * @param status             状态：PENDING / APPROVED / REJECTED
 * @param requestedBy        申请人
 * @param requestedAt        申请时间
 * @param reviewedBy         审核人
 * @param reviewedAt         审核时间
 * @param reviewRemark       审核意见
 * @param effectiveAt        生效时间
 */
public record RateChangeVO(
        String changeNo,
        String merchantNo,
        String merchantName,
        String currency,
        int beforeRateBps,
        int afterRateBps,
        long beforeFixedFeeMinor,
        long afterFixedFeeMinor,
        String reason,
        String status,
        String requestedBy,
        LocalDateTime requestedAt,
        String reviewedBy,
        LocalDateTime reviewedAt,
        String reviewRemark,
        LocalDateTime effectiveAt) {

    /**
     * 实体转出参。
     *
     * @param e        申请实体
     * @param name     商户名称，查不到时回退成商户号
     * @param currency 商户结算币种，查不到时置空
     */
    public static RateChangeVO of(MerchantRateChange e, String name, String currency) {
        return new RateChangeVO(e.getChangeNo(), e.getMerchantNo(),
                name == null ? e.getMerchantNo() : name,
                currency,
                e.getBeforeRateBps(), e.getAfterRateBps(),
                e.getBeforeFixedFeeMinor(), e.getAfterFixedFeeMinor(),
                e.getReason(), e.getStatus().name(), e.getRequestedBy(), e.getRequestedAt(),
                e.getReviewedBy(), e.getReviewedAt(), e.getReviewRemark(), e.getEffectiveAt());
    }
}