package com.chaipay.platform.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.platform.service.MetricsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/dashboard")
/**
 * 运营看板：一屏给出交易额、成功率、待结算与风险概览，数据全部实时聚合。
 */
public class DashboardController {

    private final MetricsService metricsService;

    public DashboardController(MetricsService metricsService) {
        this.metricsService = metricsService;
    }

    /**
     * 看板总览：交易、渠道、资金、风险四块核心指标。
     *
     * @return 总览指标
     */
    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public ApiResult<MetricsService.Overview> overview() {
        return ApiResult.ok(metricsService.overview());
    }
}