package com.chaipay.platform.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.platform.service.FullChainSimulationService;
import com.chaipay.platform.service.SimulationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Validated
@RestController
@RequestMapping("/api/simulation")
/**
 * 数据仿真接口：造流水与全链路数据，供演示与联调使用。
 */
public class SimulationController {

    private final SimulationService service;
    private final FullChainSimulationService fullChain;

    public SimulationController(SimulationService service, FullChainSimulationService fullChain) {
        this.service = service;
        this.fullChain = fullChain;
    }

    /**
     * 批量生成支付流水，用于把看板与列表填满。
     *
     * @param count 生成笔数
     * @param days  向前铺开的天数
     * @return 生成结果
     */
    @PostMapping("/traffic")
    public ApiResult<SimulationService.SimResult> traffic(@RequestParam(defaultValue = "30") @Min(value = 1, message = "生成笔数至少为 1")
                                                          @Max(value = 500, message = "生成笔数最多 500") int count,
                                                          @RequestParam(required = false) String merchantNo) {
        return ApiResult.ok(service.generate(count, merchantNo));
    }

    /**
     * 全链路铺演：收单、退款、拒付、清算、对账、出款、开放平台扫码、支付账户一次跑完。
     * 空库启动后调一次，运营台各页就有当日真实链路的数据可看。
     */
    @PostMapping("/bootstrap")
    public ApiResult<Map<String, Object>> bootstrap(@RequestParam(defaultValue = "40") @Min(value = 1, message = "支付笔数至少为 1")
                                                     @Max(value = 500, message = "支付笔数最多 500") int payments,
                                                     @RequestParam(defaultValue = "8")
                                                     @Min(value = 1, message = "跨境交易笔数至少为 1")
                                                     @Max(value = 200, message = "跨境交易笔数最多 200") int chaipayTrades) {
        return ApiResult.ok(fullChain.bootstrap(payments, chaipayTrades));
    }
}
