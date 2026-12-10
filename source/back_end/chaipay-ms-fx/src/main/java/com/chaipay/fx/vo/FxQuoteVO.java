package com.chaipay.fx.vo;

import com.chaipay.fx.entity.FxQuote;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;

/**
 * 报价单出参：对外只给客户价和到期时间。
 *
 * @param quoteNo        报价单号
 * @param baseCurrency   基准币种
 * @param quoteCurrency  报价币种
 * @param midRate        中间价
 * @param clientRate     客户成交价
 * @param spreadBps      点差，万分比
 * @param expiresAt      到期时间，格式化后的字符串
 */
public record FxQuoteVO(
        String quoteNo,
        String baseCurrency,
        String quoteCurrency,
        BigDecimal midRate,
        BigDecimal clientRate,
        int spreadBps,
        String expiresAt) {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 实体转 VO。 */
    public static FxQuoteVO from(FxQuote quote) {
        return new FxQuoteVO(quote.getQuoteNo(), quote.getBaseCurrency(), quote.getQuoteCurrency(),
                quote.getMidRate(), quote.getClientRate(), quote.getSpreadBps(),
                quote.getExpiresAt() == null ? null : quote.getExpiresAt().format(TIME_FORMAT));
    }
}