package com.chaipay.fx.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.fx.dto.FxDealDTO;
import com.chaipay.fx.dto.FxQuoteDTO;
import com.chaipay.fx.entity.FxDeal;
import com.chaipay.fx.entity.FxGainLoss;
import com.chaipay.fx.entity.FxPosition;
import com.chaipay.fx.entity.FxQuote;
import com.chaipay.fx.service.FxDealService;
import com.chaipay.fx.service.FxService;
import com.chaipay.fx.service.FxTraceService;
import com.chaipay.fx.support.FxRateProvider;
import com.chaipay.fx.vo.FxConvertResultVO;
import com.chaipay.fx.vo.FxTraceVO;
import com.chaipay.fx.vo.FxQuoteVO;
import com.chaipay.fx.vo.FxRateVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 换汇接口：锁汇报价、成交、交割，查报价与实时参考汇率。
 */
@Validated
@RestController
@RequestMapping("/api/fx")
public class FxController {

    private final FxService fxService;
    private final FxDealService dealService;
    private final FxRateProvider rateProvider;
    private final FxTraceService fxTrace;

    public FxController(FxService fxService, FxDealService dealService, FxRateProvider rateProvider,
                        FxTraceService fxTrace) {
        this.fxService = fxService;
        this.dealService = dealService;
        this.rateProvider = rateProvider;
        this.fxTrace = fxTrace;
    }

    /**
     * 生成锁汇报价单。
     *
     * @param request 商户号与币种对
     * @return 新建的报价单
     */
    @PostMapping("/quotes")
    @PreAuthorize("hasAuthority('fx:quote')")
    public ApiResult<FxQuote> quote(@Valid @RequestBody FxQuoteDTO request) {
        return ApiResult.ok(fxService.quote(request.merchantNo(), request.baseCurrency(), request.quoteCurrency()));
    }

    /**
     * 查询报价单，已过期的返回 410。
     *
     * @param quoteNo 报价单号
     * @return 报价单
     */
    @GetMapping("/quotes/{quoteNo}")
    @PreAuthorize("hasAuthority('fx:view')")
    public ApiResult<FxQuote> get(@PathVariable String quoteNo) {
        return ApiResult.ok(fxService.requireActive(quoteNo));
    }

    /** 报价器：输入 base 金额，返回按客户价换算的 quote 金额 */
    @GetMapping("/convert")
    @PreAuthorize("hasAuthority('fx:view')")
    public ApiResult<FxConvertResultVO> convert(@RequestParam @NotBlank(message = "报价单号不能为空") String quoteNo,
            @RequestParam @Min(value = 1, message = "换算金额必须大于 0") long amountMinor) {
        FxQuote quote = fxService.requireActive(quoteNo);
        long settle = fxService.convert(amountMinor, quote.getBaseCurrency(), quote);
        long atMid = fxService.convertAtMid(amountMinor, quote.getBaseCurrency(), quote);
        long spreadIncome = Math.max(0, atMid - settle);
        return ApiResult.ok(new FxConvertResultVO(quote.getQuoteNo(), quote.getBaseCurrency(), amountMinor,
                quote.getQuoteCurrency(), settle, atMid, spreadIncome,
                FxQuoteVO.from(quote)));
    }

    /**
     * 按锁汇报价成交：价格与金额就此确定，等到交割日再划付。
     *
     * @param request 报价单号、卖出金额、成交类型
     * @return 成交单
     */
    @PostMapping("/deals")
    @PreAuthorize("hasAuthority('fx:deal')")
    public ApiResult<FxDeal> deal(@Valid @RequestBody FxDealDTO request) {
        return ApiResult.ok(dealService.deal(request.quoteNo(), request.amountMinor(), parseDealType(request.dealType())));
    }

    /**
     * 交割：两币种资金互相划付，记复式账、动头寸、确认汇兑损益。
     *
     * @param dealNo 成交号
     * @return 交割后的成交单
     */
    @PostMapping("/deals/{dealNo}/settle")
    @PreAuthorize("hasAuthority('fx:deal')")
    public ApiResult<FxDeal> settle(@PathVariable String dealNo) {
        return ApiResult.ok(dealService.settle(dealNo));
    }

    /** 最近成交，倒序。 */
    @GetMapping("/deals")
    @PreAuthorize("hasAuthority('fx:view')")
    public ApiResult<List<FxDeal>> deals(@RequestParam(defaultValue = "20") int limit) {
        return ApiResult.ok(dealService.recent(limit));
    }

    /** 当日外汇头寸：每个币种的多空与净敞口。 */
    @GetMapping("/positions")
    @PreAuthorize("hasAuthority('fx:view')")
    public ApiResult<List<FxPosition>> positions() {
        return ApiResult.ok(dealService.positionsToday());
    }

    /** 最近汇兑损益。 */
    @GetMapping("/gain-loss")
    @PreAuthorize("hasAuthority('fx:view')")
    public ApiResult<List<FxGainLoss>> gainLosses(@RequestParam(defaultValue = "20") int limit) {
        return ApiResult.ok(dealService.gainLosses(limit));
    }

    /**
     * 换汇回溯：按业务单号给出报价、成交价、点差/透明服务费与对应凭证，一次举证完整毛利口径。
     *
     * @param refNo 业务单号（支付意图号 / 出款单号）
     * @return 回溯结果
     */
    @GetMapping("/trace")
    @PreAuthorize("hasAuthority('fx:view')")
    public ApiResult<FxTraceVO> trace(@RequestParam @NotBlank(message = "业务单号不能为空") String refNo) {
        return ApiResult.ok(fxTrace.trace(refNo));
    }

    private Enums.FxDealType parseDealType(String value) {
        if (value == null || value.isBlank()) {
            return Enums.FxDealType.SETTLE;
        }
        try {
            return Enums.FxDealType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BizException("成交类型只能是 SETTLE / SALE / BUY / SELL");
        }
    }

    /**
     * 实时参考汇率：只用于页面展示，不构成报价，实际成交以锁汇报价单为准。
     *
     * @param base  基准币种
     * @param quote 报价币种
     * @return 中间价与加了点差的客户参考价
     */
    @GetMapping("/rate")
    public ApiResult<FxRateVO> rate(@RequestParam @NotBlank(message = "基准币种不能为空")
         @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String base,
         @RequestParam @NotBlank(message = "报价币种不能为空")
         @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String quote) {
         BigDecimal mid = rateProvider.midRate(base, quote);
        BigDecimal client = mid.multiply(BigDecimal.valueOf(0.9965)).setScale(6, RoundingMode.HALF_UP);
        return ApiResult.ok(new FxRateVO(base.toUpperCase(), quote.toUpperCase(), mid, client, 35));
    }
}