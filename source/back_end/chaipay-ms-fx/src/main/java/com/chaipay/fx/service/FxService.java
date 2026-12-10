package com.chaipay.fx.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.fx.entity.FxQuote;
import com.chaipay.fx.repository.FxQuoteRepository;
import com.chaipay.fx.support.CurrencyMeta;
import com.chaipay.fx.support.FxRateProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * 换汇服务：锁汇报价、报价校验、按客户价/中间价换算金额。
 */
@Service
public class FxService {

    /** 平台默认点差 35bps，真实场景按商户等级/币种对分档 */
    private static final int DEFAULT_SPREAD_BPS = 35;

    /** 报价有效期，分钟。 */
    private static final int LOCK_MINUTES = 15;

    private final FxRateProvider rateProvider;
    private final FxQuoteRepository quoteRepository;

    public FxService(FxRateProvider rateProvider, FxQuoteRepository quoteRepository) {
        this.rateProvider = rateProvider;
        this.quoteRepository = quoteRepository;
    }

    /**
     * 生成锁汇报价单：取中间价加上平台点差作为客户价，15 分钟内有效。
     *
     * @param merchantNo 商户号
     * @param base       基准币种
     * @param quote      报价币种
     * @return 新建的报价单
     */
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

    /**
     * 取一张仍有效的报价单，过期返回 410，让前端提示重新锁汇。
     *
     * @param quoteNo 报价单号
     * @return 有效的报价单
     */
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