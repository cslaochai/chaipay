package com.corridor.fx;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 模拟的银行间汇率源：以 USD 为枢纽货币做交叉汇率。
 * 真实环境替换为 Refinitiv/Bloomberg 或流动性提供商的即期报价流。
 */
@Component
public class FxRateProvider {

    /** 1 USD 可兑换的该币种数量 */
    private static final Map<String, BigDecimal> PER_USD = Map.ofEntries(
            Map.entry("USD", new BigDecimal("1.0000")),
            Map.entry("CNY", new BigDecimal("7.1234")),
            Map.entry("EUR", new BigDecimal("0.9215")),
            Map.entry("GBP", new BigDecimal("0.7845")),
            Map.entry("JPY", new BigDecimal("155.2000")),
            Map.entry("HKD", new BigDecimal("7.8102")),
            Map.entry("SGD", new BigDecimal("1.3420")),
            Map.entry("THB", new BigDecimal("34.5000")),
            Map.entry("IDR", new BigDecimal("15800.0000")),
            Map.entry("MYR", new BigDecimal("4.4200")),
            Map.entry("AUD", new BigDecimal("1.5210")),
            Map.entry("CAD", new BigDecimal("1.3680")));

    public BigDecimal midRate(String base, String quote) {
        if (base.equalsIgnoreCase(quote)) {
            return BigDecimal.ONE;
        }
        BigDecimal perBase = PER_USD.get(base.toUpperCase());
        BigDecimal perQuote = PER_USD.get(quote.toUpperCase());
        if (perBase == null || perQuote == null) {
            throw new IllegalArgumentException("不支持的币种对：" + base + "/" + quote);
        }
        // 1 base = (1/perBase) USD = (perQuote/perBase) quote
        BigDecimal rate = perQuote.divide(perBase, 10, RoundingMode.HALF_UP);
        // 模拟盘中抖动：以分钟为单位做 ±6bps 的确定性偏移，保证同一分钟可复现
        double tick = Math.sin(LocalDateTime.now().getMinute() / 4.0) * 0.0006;
        return rate.multiply(BigDecimal.valueOf(1 + tick)).setScale(6, RoundingMode.HALF_UP);
    }

    public boolean supports(String currency) {
        return PER_USD.containsKey(currency.toUpperCase());
    }
}
