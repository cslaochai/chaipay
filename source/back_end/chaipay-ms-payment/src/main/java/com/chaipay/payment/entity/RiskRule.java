package com.chaipay.payment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 风控规则：运营配的一条阈值判断，命中后按动作放行、复核、拒绝或强制 3DS。
 * 改规则不覆盖原行，而是版本 +1 并把旧版停用，历史命中记录仍能回查到当时的口径。
 */
@TableName("risk_rule")
@Getter
@Setter
@NoArgsConstructor
public class RiskRule {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 规则号，同一规则的多版本共用。 */
    private String ruleNo;

    /** 规则名称。 */
    private String ruleName;

    /** 分组：FRAUD / AML / CREDIT / LIMIT / LIST。 */
    private Enums.RiskRuleGroup ruleGroup = Enums.RiskRuleGroup.FRAUD;

    /** 表达式，如 amount > 50000 && country in (IR,KP)。 */
    private String expression;

    /** 命中动作：PASS / REVIEW / REJECT / CHALLENGE_3DS。 */
    private Enums.RiskAction action = Enums.RiskAction.REVIEW;

    /** 优先级，数字小的先执行。 */
    private Integer priority = 100;

    /** 版本号，每次修改 +1。 */
    private Integer version = 1;

    /** 是否启用。 */
    private Boolean enabled = Boolean.TRUE;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveFrom = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveTo;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
