package com.chaipay.fx.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.fx.dto.FxQuoteDTO;
import com.chaipay.fx.entity.FxQuote;
import com.chaipay.fx.service.FxService;
import com.chaipay.fx.support.FxRateProvider;
import com.chaipay.fx.vo.FxConvertResultVO;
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
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 换汇接口：锁汇、查报价、按报价换算金额、查实时参考汇率。
 */
@Validated
@RestController
@RequestMapping("/api/fx")
public class FxController {

    private final FxService fxService;
    private final FxRateProvider rateProvider;

    public FxController(FxService fxService, FxRateProvider rateProvider) {
        this.fxService = fxService;
        this.rateProvider = rateProvider;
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