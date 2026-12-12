package com.chaipay.platform.trace;

import com.chaipay.common.base.ApiResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 交易链路查询：运营/财务按支付单号拉一笔单的完整轨迹。
 */
@RestController
@RequestMapping("/api/trace")
public class TraceController {

    private final CrossBorderTraceService traceService;

    public TraceController(CrossBorderTraceService traceService) {
        this.traceService = traceService;
    }

    /** 按支付单号查全链路。 */
    @GetMapping("/{intentNo}")
    @PreAuthorize("hasAuthority('payment:view')")
    public ApiResult<CrossBorderTraceVO> trace(@PathVariable String intentNo) {
        return ApiResult.ok(traceService.trace(intentNo));
    }
}