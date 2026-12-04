package com.corridor.fx;

import com.corridor.common.ApiResult;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;

@RestController
@RequestMapping("/api/fx")
public class FxController {

    private final FxService fxService;
    private final FxRateProvider rateProvider;

    public FxController(FxService fxService, FxRateProvider rateProvider) {
        this.fxService = fxService;
        this.rateProvider = rateProvider;
    }

    @PostMapping("/quotes")
    public ApiResult<FxQuote> quote(@RequestBody QuoteRequest request) {
        return ApiResult.ok(fxService.quote(request.merchantNo(), request.baseCurrency(), request.quoteCurrency()));
    }

    @GetMapping("/quotes/{quoteNo}")
    public ApiResult<FxQuote> get(@PathVariable String quoteNo) {
        return ApiResult.ok(fxService.requireActive(quoteNo));
    }

    /** 报价器：输入 base 金额，返回按客户价换算的 quote 金额 */
    @GetMapping("/convert")
    public ApiResult<ConvertResult> convert(@RequestParam String quoteNo, @RequestParam long amountMinor) {
        FxQuote quote = fxService.requireActive(quoteNo);
        long settle = fxService.convert(amountMinor, quote.getBaseCurrency(), quote);
        long atMid = fxService.convertAtMid(amountMinor, quote.getBaseCurrency(), quote);
        long spreadIncome = Math.max(0, atMid - settle);
        return ApiResult.ok(new ConvertResult(quote.getQuoteNo(), quote.getBaseCurrency(), amountMinor,
                quote.getQuoteCurrency(), settle, atMid, spreadIncome,
                QuoteView.from(quote)));
    }

    @GetMapping("/rate")
    public ApiResult<RateView> rate(@RequestParam String base, @RequestParam String quote) {
        BigDecimal mid = rateProvider.midRate(base, quote);
        BigDecimal client = mid.multiply(BigDecimal.valueOf(0.9965)).setScale(6, RoundingMode.HALF_UP);
        return ApiResult.ok(new RateView(base.toUpperCase(), quote.toUpperCase(), mid, client, 35));
    }

    public record QuoteRequest(@NotBlank String merchantNo, @NotBlank String baseCurrency, @NotBlank String quoteCurrency) {
    }

    public record ConvertResult(String quoteNo, String baseCurrency, long baseAmountMinor,
                                String quoteCurrency, long quoteAmountMinor, long midAmountMinor,
                                long spreadIncomeMinor, QuoteView quote) {
    }

    public record RateView(String baseCurrency, String quoteCurrency, BigDecimal midRate,
                           BigDecimal clientRate, int spreadBps) {
    }

    public record QuoteView(String quoteNo, String baseCurrency, String quoteCurrency,
                            BigDecimal midRate, BigDecimal clientRate, int spreadBps, String expiresAt) {
        static QuoteView from(FxQuote q) {
            return new QuoteView(q.getQuoteNo(), q.getBaseCurrency(), q.getQuoteCurrency(),
                    q.getMidRate(), q.getClientRate(), q.getSpreadBps(), q.getExpiresAt().toString());
        }
    }
}
