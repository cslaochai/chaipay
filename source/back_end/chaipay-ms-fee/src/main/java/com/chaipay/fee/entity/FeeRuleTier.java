package com.chaipay.fee.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 计费阶梯档位：一条规则下的金额区间与对应费率。
 *
 * <p>区间是「左闭右闭」，to 为空表示上不封顶；rate_bps 与 fixed_fee_minor 可同时存在，
 * 费用 = 金额 × rate_bps / 10000 + fixed_fee_minor，这样「0.6% + 1 元/笔」也能表达。
 */
@TableName("fee_rule_tier")
@Getter
@Setter
@NoArgsConstructor
public class FeeRuleTier {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属规则号。 */
    private String ruleNo;

    /** 档位序号，从 1 开始。 */
    private int tierNo;

    /** 区间起（分，含）。 */
    private long fromMinor;

    /** 区间止（分，含），空表示上不封顶。 */
    private Long toMinor;

    /** 费率（万分比）。 */
    private Integer rateBps;

    /** 固定费（分）。 */
    private Long fixedFeeMinor;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 金额是否落在本档：左闭右闭，to 为空视为无穷大。 */
    public boolean hit(long amountMinor) {
        return amountMinor >= fromMinor && (toMinor == null || amountMinor <= toMinor);
    }
}