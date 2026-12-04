package com.corridor.fx;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * 币种小数位与金额换算。支付系统内部一律用 long 最小单位，杜绝浮点误差。
 */
public final class CurrencyMeta {

    private static final Map<String, Integer> DECIMALS = Map.ofEntries(
            Map.entry("JPY", 0), Map.entry("KRW", 0), Map.entry("IDR", 0), Map.entry("VND", 0),
            Map.entry("KWD", 3), Map.entry("BHD", 3), Map.entry("JOD", 3),
            Map.entry("CNY", 2), Map.entry("USD", 2), Map.entry("EUR", 2), Map.entry("GBP", 2),
            Map.entry("HKD", 2), Map.entry("SGD", 2), Map.entry("THB", 2), Map.entry("MYR", 2),
            Map.entry("PHP", 2), Map.entry("AUD", 2), Map.entry("CAD", 2), Map.entry("CHF", 2));

    private CurrencyMeta() {
    }

    public static int decimals(String currency) {
        return DECIMALS.getOrDefault(currency, 2);
    }

    public static long toMinor(BigDecimal major, String currency) {
        return major.movePointRight(decimals(currency)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    public static String display(long minor, String currency) {
        return BigDecimal.valueOf(minor)
                .movePointLeft(decimals(currency))
                .setScale(decimals(currency), RoundingMode.UNNECESSARY)
                .toPlainString() + " " + currency;
    }
}
