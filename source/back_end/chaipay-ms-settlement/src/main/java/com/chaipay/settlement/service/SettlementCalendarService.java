package com.chaipay.settlement.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.settlement.entity.SettlementCalendar;
import com.chaipay.settlement.repository.SettlementCalendarRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/** 结算日历服务：把库里的节假日行收敛成「非工作日集合」，交给纯函数做日切顺延。 */
@Service
public class SettlementCalendarService {

    /** 演示默认国家，真实场景按走廊/主体取对应国家日历。 */
    public static final String DEFAULT_COUNTRY = "CN";

    private final SettlementCalendarRepository calendars;

    public SettlementCalendarService(SettlementCalendarRepository calendars) {
        this.calendars = calendars;
    }

    /** 取一段日期内被标记为 HOLIDAY / WEEKEND 的日期。 */
    public Set<LocalDate> holidays(String countryCode, LocalDate from, LocalDate to) {
        Set<LocalDate> result = new HashSet<>();
        for (SettlementCalendar c : calendars.findByCountryBetween(countryCode, from, to)) {
            if (SettlementCalendar.HOLIDAY.equals(c.getDayType())
                    || SettlementCalendar.WEEKEND.equals(c.getDayType())) {
                result.add(c.getBizDate());
            }
        }
        return result;
    }

    /**
     * 按政策规则把结算日顺延到工作日。
     *
     * @param date        原结算日
     * @param holidayRule 节假日规则
     * @return 顺延后的结算日
     */
    public LocalDate settleDate(LocalDate date, Enums.HolidayRule holidayRule) {
        if (date == null) {
            return null;
        }
        Set<LocalDate> holidays = holidays(DEFAULT_COUNTRY, date.minusDays(15), date.plusDays(15));
        return SettlementDateResolver.shift(date, holidayRule, holidays);
    }
}
