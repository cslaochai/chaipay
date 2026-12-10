package com.chaipay.fx.vo;

/**
 * 报价器出参：按客户价换算的结果，同时给出中间价口径下的差额，方便核对点差收入。
 *
 * @param quoteNo           报价单号
 * @param baseCurrency      基准币种
 * @param baseAmountMinor   输入金额，基准币种最小单位
 * @param quoteCurrency     报价币种
 * @param quoteAmountMinor  按客户价换算的结果
 * @param midAmountMinor    按中间价换算的结果
 * @param spreadIncomeMinor 点差收益，即客户价与中间价之差
 * @param quote             报价单快照
 */
public record FxConvertResultVO(
        String quoteNo,
        String baseCurrency,
        long baseAmountMinor,
        String quoteCurrency,
        long quoteAmountMinor,
        long midAmountMinor,
        long spreadIncomeMinor,
        FxQuoteVO quote) {
}