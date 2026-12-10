package com.chaipay.fx.vo;

import java.math.BigDecimal;

/**
 * 汇率出参：mid 是银行间价，client 是加了点差后的客户价。
 *
 * @param baseCurrency  基准币种
 * @param quoteCurrency 报价币种
 * @param midRate       中间价
 * @param clientRate    客户参考价
 * @param spreadBps     点差，万分比
 */
public record FxRateVO(
        String baseCurrency,
        String quoteCurrency,
        BigDecimal midRate,
        BigDecimal clientRate,
        int spreadBps) {
}