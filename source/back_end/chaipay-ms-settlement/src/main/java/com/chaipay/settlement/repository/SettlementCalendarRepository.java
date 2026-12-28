package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.SettlementCalendar;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** 结算日历仓储。 */
public interface SettlementCalendarRepository extends BaseRepository<SettlementCalendar> {

    /** 某国家某天的日历行。 */
    default Optional<SettlementCalendar> findByCountryAndDate(String countryCode, LocalDate date) {
        return Optional.ofNullable(selectOne(Wrappers.<SettlementCalendar>lambdaQuery()
                .eq(SettlementCalendar::getCountryCode, countryCode)
                .eq(SettlementCalendar::getBizDate, date)
                .last("LIMIT 1")));
    }

    /** 某国家一段日期内的日历行。 */
    default List<SettlementCalendar> findByCountryBetween(String countryCode, LocalDate from, LocalDate to) {
        return selectList(Wrappers.<SettlementCalendar>lambdaQuery()
                .eq(SettlementCalendar::getCountryCode, countryCode)
                .between(SettlementCalendar::getBizDate, from, to));
    }
}
