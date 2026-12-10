package com.chaipay.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 资金计算工具：金额一律用「最小货币单位」（分、分币）以 long 传递，只在计费、换汇这类
 * 需要小数的场合临时升到 BigDecimal，算完立即回落，避免 double 累计误差。
 */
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

    /** 把金额夹在 [min, max] 区间内，用于限额校验后的封顶处理。 */
    public static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }
}