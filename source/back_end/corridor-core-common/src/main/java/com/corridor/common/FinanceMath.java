package com.corridor.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class FinanceMath {

    private FinanceMath() {
    }

    /** 按万分比计费，四舍五入到最小单位 */
    public static long bpsOf(long amountMinor, int bps) {
        if (amountMinor <= 0 || bps <= 0) {
            return 0;
        }
        return BigDecimal.valueOf(amountMinor)
                .multiply(BigDecimal.valueOf(bps))
                .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    public static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }
}
