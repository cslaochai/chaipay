package com.chaipay.payment.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.payment.entity.RiskEvent;
import com.chaipay.payment.service.RiskService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;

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

    /**
     * 风控命中记录，只含升验与拒绝。
     *
     * @param merchantNo 商户号，可空
     * @param decision   决策类型，可空
     * @param limit      返回条数，1~500
     * @return 命中的风控事件
     */
    @GetMapping("/events")
    @PreAuthorize("hasAuthority('risk:view')")
    public ApiResult<List<RiskEvent>> events(@RequestParam(required = false) String merchantNo,
                                             @RequestParam(required = false) String decision,
                                             @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.events(merchantNo, decision, limit));
    }

    /**
     * 风控命中记录分页：服务端切页，total 是全量命中数。
     *
     * @param merchantNo 商户号，可空
     * @param decision   决策类型，可空
     * @param pageNum    页码
     * @param pageSize   每页条数
     * @return 分页结果
     */
    @GetMapping("/events/page")
    @PreAuthorize("hasAuthority('risk:view')")
    public ApiResult<com.chaipay.common.base.PageResult<RiskEvent>> eventPage(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(required = false) String decision,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.page(merchantNo, decision, pageNum, pageSize));
    }

    /**
     * 风控汇总：命中总数、升验数、拒绝数。
     *
     * @return total / stepUp / reject 三个计数
     */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('risk:view')")
    public ApiResult<Map<String, Long>> summary() {
        return ApiResult.ok(service.summary());
    }
}