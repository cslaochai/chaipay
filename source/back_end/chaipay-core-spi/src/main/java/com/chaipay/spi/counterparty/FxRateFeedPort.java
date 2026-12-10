package com.chaipay.spi.counterparty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 汇率行情源：央行中间价与市场即期，作为报价基准与账务折算依据，落 fx_rate_history。
 */
public interface FxRateFeedPort {

    /** 取最新价，key 是币种对，如 USDCNY。 */
    Map<String, BigDecimal> latest(List<String> pairs);

    /** 取某日历史价，账务折算与回溯都用它。 */
    BigDecimal historical(String pair, LocalDate date);
}
