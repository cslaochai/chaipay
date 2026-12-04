package com.corridor.chaipay.controller;

import com.corridor.chaipay.dto.ChaipayPrecreateRequest;
import com.corridor.chaipay.dto.ChaipayRefundRequest;
import com.corridor.chaipay.service.ChaipayService;
import com.corridor.chaipay.vo.ChaipayTradeVO;
import com.corridor.common.ApiResult;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * chaipay 产品入口（商户/收银台调用）。/notify 是开放平台回调进来的口子，
 * 应答是协议要求的裸文本，所以单独一个方法、不包 ApiResult。
 */
@RestController
@RequestMapping("/api/chaipay")
public class ChaipayController {

    private final ChaipayService chaipay;

    public ChaipayController(ChaipayService chaipay) {
        this.chaipay = chaipay;
    }

    @PostMapping("/precreate")
    public ApiResult<ChaipayTradeVO> precreate(@Valid @RequestBody ChaipayPrecreateRequest request) {
        return ApiResult.ok(chaipay.precreate(request));
    }

    @GetMapping("/trades")
    public ApiResult<List<ChaipayTradeVO>> trades(@RequestParam(defaultValue = "50") int limit) {
        return ApiResult.ok(chaipay.list(limit));
    }

    @GetMapping("/{intentNo}")
    public ApiResult<ChaipayTradeVO> detail(@PathVariable String intentNo) {
        return ApiResult.ok(chaipay.detail(intentNo));
    }

    /** 主动查单：付款结果以网关为准，查到已付会补入账 */
    @GetMapping("/{intentNo}/query")
    public ApiResult<ChaipayTradeVO> query(@PathVariable String intentNo) {
        return ApiResult.ok(chaipay.query(intentNo));
    }

    @PostMapping("/{intentNo}/close")
    public ApiResult<ChaipayTradeVO> close(@PathVariable String intentNo) {
        return ApiResult.ok(chaipay.close(intentNo));
    }

    @PostMapping("/{intentNo}/refund")
    public ApiResult<ChaipayTradeVO> refund(@PathVariable String intentNo,
                                            @Valid @RequestBody ChaipayRefundRequest request) {
        return ApiResult.ok(chaipay.refund(intentNo, request.amountMinor(), request.reason()));
    }

    /**
     * 异步通知入口。平台只认 "success" 这一个词，收到别的会按 2s/4s/8s 重试。
     */
    @PostMapping(value = "/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public String notify(@RequestParam Map<String, String> params) {
        return chaipay.notify(params);
    }

    /**
     * 拉取 chaipay 当天的对账单，直接回 CSV 文本。
     * 它跟本地流水比出来的差异，才是「对账」这一节要讲的东西。
     */
    @GetMapping(value = "/bill", produces = MediaType.TEXT_PLAIN_VALUE)
    public String bill(@RequestParam(required = false) String date) {
        return chaipay.bill(date == null || date.isBlank() ? LocalDate.now() : LocalDate.parse(date));
    }
}
