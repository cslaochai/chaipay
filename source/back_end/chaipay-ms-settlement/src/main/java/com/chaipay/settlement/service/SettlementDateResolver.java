package com.chaipay.settlement.service;

import com.chaipay.common.enums.Enums;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

/**
 * 结算日顺延：把 T+N 日切落到日历上的工作日。
 *
 * <p>纯函数、不碰日历表，便于用行为测试锁住「节假日顺延生效」这条口径；
 * 日历数据由 {@link SettlementCalendarService} 从库里加载后以「非工作日集合」传入。
 */
public final class SettlementDateResolver {

    /** 顺延最多找几天，防止日历数据异常时死循环。 */
    private static final int MAX_SHIFT_DAYS = 15;

    private SettlementDateResolver() {
    }

    private static boolean weekend(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }

    /** 是否非工作日：周末或日历标记的节假日。 */
    public static boolean nonWorking(LocalDate date, Set<LocalDate> holidays) {
        return weekend(date) || (holidays != null && holidays.contains(date));
    }

    /**
     * 按节假日规则把结算日落到工作日。
     *
     * @param date      原结算日
     * @param rule      NEXT 顺延到下一个工作日 / WORKDAY 提前到上一个工作日 / NONE 不顺延
     * @param holidays  日历标记的节假日集合，可空（空时只按周末判断）
     * @return 落到工作日后的结算日
     */
    public static LocalDate shift(LocalDate date, Enums.HolidayRule rule, Set<LocalDate> holidays) {
        if (date == null || rule == null || rule == Enums.HolidayRule.NONE) {
            return date;
        }
        if (!nonWorking(date, holidays)) {
            return date;
        }
        int step = rule == Enums.HolidayRule.NEXT ? 1 : -1;
        LocalDate cursor = date;
        for (int i = 0; i < MAX_SHIFT_DAYS && nonWorking(cursor, holidays); i++) {
            cursor = cursor.plusDays(step);
        }
        return cursor;
    }
}
