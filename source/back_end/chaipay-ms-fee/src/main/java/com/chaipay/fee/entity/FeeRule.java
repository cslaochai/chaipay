package com.chaipay.fee.entity;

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
 * 计费规则：谁付、按什么算、算多少，一行一条，按「范围 + 费用类型」组合命中。
 *
 * <p>费率本身不放在这张表上，而是放到 {@link FeeRuleTier} 的档位里——
 * 同一个规则可能有 0~1000 元 0.6%、1000 元以上 0.5% 这种阶梯，压成单值就表达不了。
 */
@TableName("fee_rule")
@Getter
@Setter
@NoArgsConstructor
public class FeeRule {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 规则号，对外唯一标识。 */
    private String ruleNo;

    /** 规则名称。 */
    private String ruleName;

    /** 作用范围：GLOBAL / CHANNEL / PRODUCT / MERCHANT。 */
    private String scope;

    /** 范围取值：通道编码、产品编码或商户号，GLOBAL 为空。 */
    private String scopeRef;

    /** 费用类型：INTERCHANGE / ASSESSMENT / MARKUP / FX_MARKUP / CROSS_BORDER / CHARGEBACK / PAYOUT / SERVICE。 */
    private String feeType;

    /** 承担方：MERCHANT / PLATFORM / CUSTOMER。 */
    private String payer;

    /** 计费方式：PERCENT / FIXED / TIER。 */
    private String calcMode;

    /** 计费基数：AMOUNT 金额 / COUNT 笔数。 */
    private String baseField = "AMOUNT";

    /** 计费币种，ISO 4217。 */
    private String currency;

    /** 优先级，数字小的先命中。 */
    private int priority = 100;

    /** 生效时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveFrom = LocalDateTime.now();

    /** 失效时间，空表示长期有效。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveTo;

    /** 状态：ENABLED / DISABLED。 */
    private String status = "ENABLED";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 是否在有效期内且启用，路由到计费引擎前先过这一关。 */
    public boolean active(LocalDateTime at) {
        if (!"ENABLED".equals(status)) {
            return false;
        }
        if (effectiveFrom != null && at.isBefore(effectiveFrom)) {
            return false;
        }
        return effectiveTo == null || !at.isAfter(effectiveTo);
    }
}