package com.chaipay.simulation;

import com.chaipay.common.ApiResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/simulation")
public class SimulationController {

    private final SimulationService service;
    private final FullChainSimulationService fullChain;

    public SimulationController(SimulationService service, FullChainSimulationService fullChain) {
        this.service = service;
        this.fullChain = fullChain;
    }

    @PostMapping("/traffic")
    public ApiResult<SimulationService.SimResult> traffic(@RequestParam(defaultValue = "30") int count,
                                                          @RequestParam(required = false) String merchantNo) {
        return ApiResult.ok(service.generate(count, merchantNo));
    }

    /**
     * 全链路铺演：收单、退款、拒付、清算、对账、出款、开放平台扫码、支付账户一次跑完。
     * 空库启动后调一次，运营台各页就有当日真实链路的数据可看。
     */
    @PostMapping("/bootstrap")
    public ApiResult<Map<String, Object>> bootstrap(@RequestParam(defaultValue = "40") int payments,
                                                     @RequestParam(defaultValue = "8") int chaipayTrades) {
        return ApiResult.ok(fullChain.bootstrap(payments, chaipayTrades));
    }
}
