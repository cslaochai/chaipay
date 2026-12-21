package com.chaipay.payment.vo;

import java.time.LocalDate;
import java.util.List;

/**
 * 日对账单。
 *
 * <p>运营和财务看的是同一份东西：这一天收了多少笔、退了多少、扣了多少手续费、应该结多少。
 * 金额一律按结算币种分别汇总，不做跨币种加总——不同币种相加得到的数字没有意义。
 *
 * @param billDate  对账日
 * @param totals    按币种汇总
 * @param merchants 按商户汇总（前 50 名，按交易额倒序）
 * @param details   当日交易明细（最近 200 笔）
 */
public record DailyBillVO(LocalDate billDate,
                          List<CurrencyTotal> totals,
                          List<MerchantLine> merchants,
                          List<DetailLine> details) {

    /**
     * 币种汇总行。
     *
     * @param currency     币种
     * @param txCount      交易笔数
     * @param grossMinor   交易金额（分）
     * @param feeMinor     手续费（分）
     * @param refundCount  退款笔数
     * @param refundMinor  退款金额（分）
     * @param netMinor     净额 = 交易金额 - 退款金额 - 手续费
     */
    public record CurrencyTotal(String currency, long txCount, long grossMinor, long feeMinor,
                                long refundCount, long refundMinor, long netMinor) {
    }

    /**
     * 商户汇总行。
     */
    public record MerchantLine(String merchantNo, String merchantName, String currency,
                               long txCount, long grossMinor, long feeMinor) {
    }

    /**
     * 明细行：只保留对账需要的字段。
     */
    public record DetailLine(String intentNo, String orderNo, String merchantNo, String merchantName,
                             long amountMinor, long feeMinor, String currency, String status,
                             java.time.LocalDateTime createdAt) {
    }
}
