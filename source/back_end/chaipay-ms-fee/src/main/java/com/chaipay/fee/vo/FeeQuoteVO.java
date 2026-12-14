package com.chaipay.fee.vo;

import java.util.List;

/**
 * 计费结果：商户费、平台成本、毛利，外加逐项构成，供试算与定价快照共用。
 *
 * @param currency           币种
 * @param merchantFeeMinor   向商户收取的合计（分）
 * @param platformCostMinor  平台承担的通道/卡组织成本（分）
 * @param revenueMinor       毛利（分）
 * @param effectiveRateBps   综合费率（万分比），便于商户横向比价
 * @param components         逐项构成
 */
public record FeeQuoteVO(String currency, long merchantFeeMinor, long platformCostMinor, long revenueMinor,
                         int effectiveRateBps, List<Component> components) {

    /**
     * 单项费用构成。
     *
     * @param feeType    费用类型
     * @param payer      承担方
     * @param ruleNo     命中的规则号
     * @param calcMode   计费方式
     * @param rateBps    执行费率（万分比）
     * @param fixedMinor 固定费（分）
     * @param feeMinor   本项费用（分）
     */
    public record Component(String feeType, String payer, String ruleNo, String calcMode,
                            int rateBps, long fixedMinor, long feeMinor) {
    }
}