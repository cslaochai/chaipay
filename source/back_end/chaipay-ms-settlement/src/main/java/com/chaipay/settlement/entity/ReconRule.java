package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 对账规则：跟谁对、按什么字段匹配、允许多大金额容差。
 *
 * <p>容差不是「差不多就行」，而是用来吸收渠道按分取整造成的 1~2 分差异；
 * 容差设大了，真差错会被当匹配放过，所以这里上限收在 100 分。
 */
@TableName("recon_rule")
@Getter
@Setter
@NoArgsConstructor
public class ReconRule {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 规则号。 */
    private String ruleNo;

    /** 范围：CHANNEL / BANK / MERCHANT。 */
    private String scope;

    /** 范围取值。 */
    private String scopeRef;

    /** 匹配字段组合，如 channelRef 或 channelRef+amount。 */
    private String matchField;

    /** 金额容差（分）。 */
    private long toleranceMinor;

    /** 优先级，数字小的先命中。 */
    private int priority = 100;

    /** 状态：ENABLED / DISABLED。 */
    private String status = "ENABLED";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}