package com.chaipay.agent.controller;

import com.chaipay.agent.service.AgentAdminService;
import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageParam;
import com.chaipay.common.base.PageResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 代理服务的运营侧接口：跨代理看名下商户、分佣、结算。
 *
 * <p>代理本人不调这组接口，他们走 /api/agent/portal/*，代理号由登录态决定。
 * 这里按代理号筛选，权限点与侧栏菜单一一对应。
 */
@RestController
@RequestMapping("/api/agent/admin")
public class AgentAdminController {

    private final AgentAdminService service;

    public AgentAdminController(AgentAdminService service) {
        this.service = service;
    }

    /** 代理列表：带商户数与分佣概况，页面顶部的代理筛选就取这里。 */
    @GetMapping("/agents")
    @PreAuthorize("hasAnyAuthority('agent:merchant:view', 'agent:commission:view', 'agent:settle:view')")
    public ApiResult<List<AgentAdminService.AgentRow>> agents() {
        return ApiResult.ok(service.agents());
    }

    /** 名下商户分页。 */
    @GetMapping("/merchants")
    @PreAuthorize("hasAuthority('agent:merchant:view')")
    public ApiResult<PageResult<AgentAdminService.MerchantRow>> merchants(
            @RequestParam(required = false) String agentNo,
            @RequestParam(required = false) String keyword,
            @ModelAttribute PageParam param) {
        return ApiResult.ok(service.merchants(agentNo, keyword, param));
    }

    /** 分佣明细分页。 */
    @GetMapping("/commissions")
    @PreAuthorize("hasAuthority('agent:commission:view')")
    public ApiResult<PageResult<AgentAdminService.CommissionRow>> commissions(
            @RequestParam(required = false) String agentNo,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String merchantNo,
            @ModelAttribute PageParam param) {
        return ApiResult.ok(service.commissions(agentNo, status, merchantNo, param));
    }

    /** 代理结算分页。 */
    @GetMapping("/settles")
    @PreAuthorize("hasAuthority('agent:settle:view')")
    public ApiResult<PageResult<AgentAdminService.SettleRow>> settles(
            @RequestParam(required = false) String agentNo,
            @RequestParam(required = false) String status,
            @ModelAttribute PageParam param) {
        return ApiResult.ok(service.settles(agentNo, status, param));
    }
}
