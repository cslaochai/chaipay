package com.chaipay.payment.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 风控规则：运营配的一条阈值判断，命中后按动作放行、复核、拒绝或强制 3DS。
 * 改规则不覆盖原行，而是版本 +1 并把旧版停用，历史命中记录仍能回查到当时的口径。
 */
@Entity
@Table(name = "risk_rule",
        uniqueConstraints = @UniqueConstraint(name = "uk_risk_rule_no_ver", columnNames = {"rule_no", "version"}),
        indexes = @Index(name = "idx_risk_rule_group", columnList = "rule_group, enabled"))
@Getter
@Setter
@NoArgsConstructor
public class RiskRule {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 规则号，同一规则的多版本共用。 */
    @Column(name = "rule_no", nullable = false, length = 40)
    private String ruleNo;

    /** 规则名称。 */
    @Column(name = "rule_name", nullable = false, length = 80)
    private String ruleName;

    /** 分组：FRAUD / AML / CREDIT / LIMIT / LIST。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "rule_group", nullable = false, length = 24)
    private Enums.RiskRuleGroup ruleGroup = Enums.RiskRuleGroup.FRAUD;

    /** 表达式，如 amount > 50000 && country in (IR,KP)。 */
    @Column(nullable = false, length = 500)
    private String expression;

    /** 命中动作：PASS / REVIEW / REJECT / CHALLENGE_3DS。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.RiskAction action = Enums.RiskAction.REVIEW;

    /** 优先级，数字小的先执行。 */
    @Column(nullable = false)
    private int priority = 100;

    /** 版本号，每次修改 +1。 */
    @Column(nullable = false)
    private int version = 1;

    /** 是否启用。 */
    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "effective_from", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveFrom = LocalDateTime.now();

    @Column(name = "effective_to")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveTo;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
