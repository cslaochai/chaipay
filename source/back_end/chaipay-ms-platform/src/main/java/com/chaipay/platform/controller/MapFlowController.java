package com.chaipay.platform.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.platform.service.MapFlowService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 资金流向地图接口：全球跨境结算 + 国内支付流转两张图的链路数据。
 */
@RestController
@RequestMapping("/api/map/flow")
public class MapFlowController {

    private final MapFlowService service;

    public MapFlowController(MapFlowService service) {
        this.service = service;
    }

    /**
     * 全球资金流向，供首页地图展示。
     */
    @GetMapping("/global")
    @PreAuthorize("hasAuthority('flow:view')")
    public ApiResult<MapFlowService.GlobalFlow> global() {
        return ApiResult.ok(service.global());
    }

    /**
     * 国内各省交易热力。
     */
    @GetMapping("/domestic")
    @PreAuthorize("hasAuthority('flow:view')")
    public ApiResult<MapFlowService.DomesticFlow> domestic() {
        return ApiResult.ok(service.domestic());
    }
}