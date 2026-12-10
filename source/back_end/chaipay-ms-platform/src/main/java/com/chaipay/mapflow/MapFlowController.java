package com.chaipay.mapflow;

import com.chaipay.common.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    @GetMapping("/global")
    public ApiResult<MapFlowService.GlobalFlow> global() {
        return ApiResult.ok(service.global());
    }

    @GetMapping("/domestic")
    public ApiResult<MapFlowService.DomesticFlow> domestic() {
        return ApiResult.ok(service.domestic());
    }
}
