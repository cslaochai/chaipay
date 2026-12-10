package com.chaipay.settlement;

import com.chaipay.common.id.SnowflakeId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

    /** 周期类型：T0 实时 / T1 / T3 / WEEKLY 周结 / MONTHLY 月结 */
    public static final String T0 = "T0";

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "schedule_no", nullable = false, length = 40)
    private String scheduleNo;

    /** 作用范围：GLOBAL / MERCHANT / CHANNEL / CURRENCY */
    @Column(nullable = false, length = 16)
    private String scope = "GLOBAL";

    /** 范围取值，GLOBAL 时留空 */
    @Column(name = "scope_ref", length = 40)
    private String scopeRef;

    @Column(nullable = false, length = 16)
    private String cycleType = T0;

    @Column(nullable = false, length = 8)
    private String cutoffTime = "23:59:59";

    /** 起打金额（分），不足顺延 */
    @Column(nullable = false)
    private long minAmountMinor = 0;

    @Column(nullable = false, length = 3)
    private String currency = "*";

    /** 节假日规则：NEXT 顺延 / WORKDAY 提前 / NONE 不顺延 */
    @Column(nullable = false, length = 16)
    private String holidayRule = "NEXT";

    @Column(nullable = false, length = 12)
    private String status = "ENABLED";

    @Column(nullable = false)
    private LocalDateTime effectiveFrom = LocalDateTime.now();

    private LocalDateTime effectiveTo;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    /** T+N 的 N；周结/月结按 7 / 30 天粗算，够跑演示 */
    public int settleDelayDays() {
        return switch (cycleType) {
            case "T0" -> 0;
            case "T1" -> 1;
            case "T3" -> 3;
            case "WEEKLY" -> 7;
            case "MONTHLY" -> 30;
            default -> 0;
        };
    }
}
