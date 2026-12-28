package com.chaipay.settlement;

import com.chaipay.common.enums.Enums;
import com.chaipay.settlement.service.SettlementDateResolver;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** F-011：节假日与周末顺延生效，NONE 不顺延。 */
class SettlementDateResolverTest {

    // 2026-12-26 是周六
    private static final LocalDate SAT = LocalDate.of(2026, 12, 26);
    private static final LocalDate SUN = LocalDate.of(2026, 12, 27);
    private static final LocalDate MON = LocalDate.of(2026, 12, 28);
    private static final LocalDate FRI = LocalDate.of(2026, 12, 25);

    @Test
    void 周末识别() {
        assertTrue(SettlementDateResolver.nonWorking(SAT, Set.of()));
        assertTrue(SettlementDateResolver.nonWorking(SUN, Set.of()));
        assertFalse(SettlementDateResolver.nonWorking(MON, Set.of()));
    }

    @Test
    void NEXT规则把周末顺延到下一个工作日() {
        assertEquals(MON, SettlementDateResolver.shift(SAT, Enums.HolidayRule.NEXT, Set.of()));
        assertEquals(MON, SettlementDateResolver.shift(SUN, Enums.HolidayRule.NEXT, Set.of()));
    }

    @Test
    void WORKDAY规则把周末提前到上一个工作日() {
        assertEquals(FRI, SettlementDateResolver.shift(SAT, Enums.HolidayRule.WORKDAY, Set.of()));
        assertEquals(FRI, SettlementDateResolver.shift(SUN, Enums.HolidayRule.WORKDAY, Set.of()));
    }

    @Test
    void NONE规则不顺延() {
        assertEquals(SAT, SettlementDateResolver.shift(SAT, Enums.HolidayRule.NONE, Set.of()));
        assertEquals(SAT, SettlementDateResolver.shift(SAT, null, Set.of()));
    }

    @Test
    void 工作日不命中节假日时保持原日() {
        assertEquals(MON, SettlementDateResolver.shift(MON, Enums.HolidayRule.NEXT, Set.of()));
    }

    @Test
    void 日历标记的节假日连续顺延() {
        // 12-28 周一、12-29 周二都标为节假日，NEXT 应跳到 12-30 周三
        Set<LocalDate> holidays = Set.of(MON, MON.plusDays(1));
        assertEquals(MON.plusDays(2), SettlementDateResolver.shift(MON, Enums.HolidayRule.NEXT, holidays));
    }

    @Test
    void 假日连着周末一起顺延() {
        // 周五 + 周六周日都非工作日，WORKDAY 从周六往前跳到周四
        Set<LocalDate> holidays = Set.of(FRI);
        assertEquals(FRI.minusDays(1), SettlementDateResolver.shift(SAT, Enums.HolidayRule.WORKDAY, holidays));
    }
}
