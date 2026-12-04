package com.corridor.fx;

import com.corridor.common.BizException;
import com.corridor.common.IdGen;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
public class FxService {

    /** 平台默认点差 35bps，真实场景按商户等级/币种对分档 */
    private static final int DEFAULT_SPREAD_BPS = 35;
    private static final int LOCK_MINUTES = 15;

    private final FxRateProvider rateProvider;
    private final FxQuoteRepository quoteRepository;

    public FxService(FxRateProvider rateProvider, FxQuoteRepository quoteRepository) {
        this.rateProvider = rateProvider;
        this.quoteRepository = quoteRepository;
    }

    @Transactional
    public FxQuote quote(String merchantNo, String base, String quote) {
        if (!rateProvider.supports(base) || !rateProvider.supports(quote)) {
            throw new BizException("不支持的币种对：" + base + "/" + quote);
        }
        BigDecimal mid = rateProvider.midRate(base, quote);
        // 客户价低于中间价，差额即平台汇兑收益（客户卖出 base 换 quote）
        BigDecimal clientRate = mid.multiply(BigDecimal.valueOf(1 - DEFAULT_SPREAD_BPS / 10000.0))
                .setScale(6, RoundingMode.HALF_UP);

        FxQuote q = new FxQuote();
        q.setQuoteNo(IdGen.next("FXQ"));
        q.setMerchantNo(merchantNo);
        q.setBaseCurrency(base.toUpperCase());
        q.setQuoteCurrency(quote.toUpperCase());
        q.setMidRate(mid);
        q.setClientRate(clientRate);
        q.setSpreadBps(DEFAULT_SPREAD_BPS);
        q.setExpiresAt(LocalDateTime.now().plusMinutes(LOCK_MINUTES));
        return quoteRepository.save(q);
    }

    public FxQuote requireActive(String quoteNo) {
        FxQuote q = quoteRepository.findByQuoteNo(quoteNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "报价单不存在：" + quoteNo));
        if (q.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BizException(HttpStatus.GONE, "报价单已过期，请重新锁汇：" + quoteNo);
        }
        return q;
    }

    /** 按客户价把 base 金额换算为 quote 金额（最小单位） */
    public long convert(long baseMinor, String baseCurrency, FxQuote quote) {
        BigDecimal major = BigDecimal.valueOf(baseMinor)
                .movePointLeft(CurrencyMeta.decimals(baseCurrency));
        BigDecimal converted = major.multiply(quote.getClientRate());
        return CurrencyMeta.toMinor(converted, quote.getQuoteCurrency());
    }

    /** 按中间价换算，用于计算平台点差收益 */
    public long convertAtMid(long baseMinor, String baseCurrency, FxQuote quote) {
        BigDecimal major = BigDecimal.valueOf(baseMinor)
                .movePointLeft(CurrencyMeta.decimals(baseCurrency));
        BigDecimal converted = major.multiply(quote.getMidRate());
        return CurrencyMeta.toMinor(converted, quote.getQuoteCurrency());
    }
}
