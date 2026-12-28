package com.chaipay.fx.vo;

import java.math.BigDecimal;

/**
 * 换汇回溯结果：一笔业务单的报价、成交价、点差/服务费与对应凭证，一次给全。
 *
 * @param refNo            业务单号
 * @param quoteNo          报价号
 * @param baseCurrency     卖出币种
 * @param quoteCurrency    买入币种
 * @param midRate          中间价
 * @param clientRate       客户成交价
 * @param spreadBps        点差（基点）
 * @param usedAmountMinor  使用的 base 金额（分）
 * @param serviceFeeMinor  透明汇兑服务费（分，买入币种）
 * @param dealNo           成交号，未成交为空
 * @param dealRate         成交价，未成交为空
 * @param convertedMinor   成交换算金额（分）
 * @param voucherNo        记账凭证号，未交割为空
 * @param glNo             损益号，未确认损益为空
 * @param netGainMinor     汇兑净损益（分）
 * @param allocationCount  成交分摊条数
 */
public record FxTraceVO(String refNo, String quoteNo, String baseCurrency, String quoteCurrency,
                        BigDecimal midRate, BigDecimal clientRate, int spreadBps,
                        long usedAmountMinor, long serviceFeeMinor,
                        String dealNo, BigDecimal dealRate, Long convertedMinor,
                        String voucherNo, String glNo, long netGainMinor, int allocationCount) {
}
