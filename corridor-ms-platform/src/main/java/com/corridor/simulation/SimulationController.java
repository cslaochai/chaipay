package com.corridor.simulation;

import com.corridor.common.ApiResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/simulation")
public class SimulationController {

    private final SimulationService service;

    public SimulationController(SimulationService service) {
        this.service = service;
    }

    @PostMapping("/traffic")
    public ApiResult<SimulationService.SimResult> traffic(@RequestParam(defaultValue = "30") int count,
                                                          @RequestParam(required = false) String merchantNo) {
        return ApiResult.ok(service.generate(count, merchantNo));
    }
}
