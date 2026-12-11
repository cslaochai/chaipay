package com.chaipay.settlement.entity;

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
 * 结算政策：T+1 还是 T+3、几点日切、多少钱起打、遇节假日怎么顺延。
 * 这是「平台什么时候该给商户打钱」的唯一依据，跑批与出款都读它。
 */
@Entity
@Table(name = "payout_schedule",
        uniqueConstraints = @UniqueConstraint(name = "uk_schedule_no", columnNames = {"schedule_no"}),
        indexes = @Index(name = "idx_schedule_scope", columnList = "scope, scope_ref"))
@Getter
@Setter
@NoArgsConstructor
public class PayoutSchedule {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 计划号。 */
    @Column(name = "schedule_no", nullable = false, length = 40)
    private String scheduleNo;

    /** 作用范围：GLOBAL / MERCHANT / CHANNEL / CURRENCY */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.ScheduleScope scope = Enums.ScheduleScope.GLOBAL;

    /** 范围取值，GLOBAL 时留空 */
    @Column(name = "scope_ref", length = 40)
    private String scopeRef;

    /** 结算周期：T0 当日结、T1 次日结、WEEKLY 周结。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.SettleCycle cycleType = Enums.SettleCycle.T0;

    /** 当日截单时间，超过顺延到下一个周期。 */
    @Column(nullable = false, length = 8)
    private String cutoffTime = "23:59:59";

    /** 起打金额（分），不足顺延 */
    @Column(nullable = false)
    private long minAmountMinor = 0;

    /** 适用币种，星号表示全部。 */
    @Column(nullable = false, length = 3)
    private String currency = "*";

    /** 节假日规则：NEXT 顺延 / WORKDAY 提前 / NONE 不顺延 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.HolidayRule holidayRule = Enums.HolidayRule.NEXT;

    /** 状态：启用 / 停用。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.ScheduleStatus status = Enums.ScheduleStatus.ENABLED;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveFrom = LocalDateTime.now();

    /** 生效截止时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveTo;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** T+N 的 N；周结/月结按 7 / 30 天粗算，够跑演示 */
    public int settleDelayDays() {
        return switch (cycleType) {
            case T0 -> 0;
            case T1 -> 1;
            case T3 -> 3;
            case WEEKLY -> 7;
            case MONTHLY -> 30;
        };
    }
}
