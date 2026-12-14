package com.chaipay.fee.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 计费规则维护入参：规则头 + 阶梯档位一次提交，避免前端分两次调用出现「有头无档」的脏数据。
 *
 * @param ruleNo        规则号，为空表示新建
 * @param ruleName      规则名称
 * @param scope         作用范围：GLOBAL / CHANNEL / PRODUCT / MERCHANT
 * @param scopeRef      范围取值
 * @param feeType       费用类型
 * @param payer         承担方：MERCHANT / PLATFORM / CUSTOMER
 * @param calcMode      计费方式：PERCENT / FIXED / TIER
 * @param baseField     计费基数：AMOUNT / COUNT
 * @param currency      计费币种
 * @param priority      优先级，数字小的先命中
 * @param effectiveFrom 生效时间
 * @param effectiveTo   失效时间，空表示长期
 * @param status        状态：ENABLED / DISABLED
 * @param tiers         阶梯档位，空表示按 0 计
 */
public record FeeRuleDTO(String ruleNo, String ruleName, String scope, String scopeRef, String feeType,
                         String payer, String calcMode, String baseField, String currency, Integer priority,
                         LocalDateTime effectiveFrom, LocalDateTime effectiveTo, String status,
                         List<TierDTO> tiers) {

    /**
     * 阶梯档位入参。
     *
     * @param tierNo         档位序号，从 1 开始
     * @param fromMinor      区间起（分，含）
     * @param toMinor        区间止（分，含），空表示上不封顶
     * @param rateBps        费率（万分比）
     * @param fixedFeeMinor  固定费（分）
     */
    public record TierDTO(int tierNo, long fromMinor, Long toMinor, Integer rateBps, Long fixedFeeMinor) {
    }
}