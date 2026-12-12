package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 结算政策：T+1 还是 T+3、几点日切、多少钱起打、遇节假日怎么顺延。
 * 这是「平台什么时候该给商户打钱」的唯一依据，跑批与出款都读它。
 */
@TableName("payout_schedule")
@Getter
@Setter
@NoArgsConstructor
public class PayoutSchedule {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 计划号。 */
    @TableField("schedule_no")
    private String scheduleNo;

    /** 作用范围：GLOBAL / MERCHANT / CHANNEL / CURRENCY */
    private Enums.ScheduleScope scope = Enums.ScheduleScope.GLOBAL;

    /** 范围取值，GLOBAL 时留空 */
    @TableField("scope_ref")
    private String scopeRef;

    /** 结算周期：T0 当日结、T1 次日结、WEEKLY 周结。 */
    private Enums.SettleCycle cycleType = Enums.SettleCycle.T0;

    /** 当日截单时间，超过顺延到下一个周期。 */
    private String cutoffTime = "23:59:59";

    /** 起打金额（分），不足顺延 */
    private long minAmountMinor = 0;

    /** 适用币种，星号表示全部。 */
    private String currency = "*";

    /** 节假日规则：NEXT 顺延 / WORKDAY 提前 / NONE 不顺延 */
    private Enums.HolidayRule holidayRule = Enums.HolidayRule.NEXT;

    /** 状态：启用 / 停用。 */
    private Enums.ScheduleStatus status = Enums.ScheduleStatus.ENABLED;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveFrom = LocalDateTime.now();

    /** 生效截止时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveTo;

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
