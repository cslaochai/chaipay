package com.chaipay.spi.counterparty;

import java.util.List;

/**
 * 外汇流动性提供方（合作银行或经纪商）：询价、锁汇成交、交割，以及本方在各币种的头寸。
 */
public interface FxLiquidityPort {

    /** 询价，tenor 传 SPOT 或 1W、1M 这类期限。 */
    FxQuote quote(String pair, long amountMinor, String tenor);

    /** 确认成交，落 fx_deal。 */
    FxDeal confirm(String quoteId);

    /** 查某币种头寸。 */
    List<Position> positions(String currency);

    record FxQuote(String quoteId, String pair, double rate, String validUntil) {
    }

    record FxDeal(String dealNo, String pair, double rate, long amountMinor, String valueDate) {
    }

    record Position(String currency, long bookMinor, long availableMinor, long unsettledMinor) {
    }
}
