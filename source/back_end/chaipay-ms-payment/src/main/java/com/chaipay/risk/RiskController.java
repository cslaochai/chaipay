package com.chaipay.risk;

import com.chaipay.common.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 风控事件只读接口。写入口在交易链路里（风控命中时自动落库），
 * 运营台只负责查和复盘，不允许手工改决策。
 */
@RestController
@RequestMapping("/api/risk")
public class RiskController {

    private final RiskService service;

    public RiskController(RiskService service) {
        this.service = service;
    }

    @GetMapping("/events")
    public ApiResult<List<RiskEvent>> events(@RequestParam(required = false) String merchantNo,
                                             @RequestParam(required = false) String decision,
                                             @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.events(merchantNo, decision, limit));
    }

    @GetMapping("/summary")
    public ApiResult<Map<String, Long>> summary() {
        return ApiResult.ok(service.summary());
    }
}
