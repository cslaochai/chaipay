package com.chaipay.agent.controller;

import com.chaipay.agent.context.AgentContext;
import com.chaipay.agent.entity.AgentSettle;
import com.chaipay.agent.entity.AgentWalletTxn;
import com.chaipay.agent.service.AgentPortalService;
import com.chaipay.common.base.ApiResult;
import com.chaipay.common.enums.Enums;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 代理自助控制台。
 *
 * <p>与商户控制台（/api/mch）同构，差别在主体：这里的代理号从登录态取，
 * 代理只能看到自己发展的商户与自己拿到的分佣。
 *
 * <p>权限点用 agent:**，与运营台的 merchant:* / settlement:* 完全隔离：
 * 平台岗进不来，代理也调不到运营台接口。
 */
@Validated
@RestController
@RequestMapping("/api/agent")
public class AgentPortalController {

    private final AgentPortalService portal;

    public AgentPortalController(AgentPortalService portal) {
        this.portal = portal;
    }

    /**
     * 代理档案与钱包概况。
     *
     * <p>不加权限点：这是登录主体自己的身份信息，和 /api/auth/info 同级。
     * 访问范围仍由 /api/agent/** 的主体校验限住，别的代理看不到。
     */
    @GetMapping("/profile")
    public ApiResult<AgentPortalService.Profile> profile() {
        return ApiResult.ok(portal.profile(AgentContext.agentNo()));
    }

    /**
     * 总览：名下商户数、分佣累计、待结算与可用余额。
     */
    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('agent:merchant:view')")
    public ApiResult<AgentPortalService.Overview> overview() {
        return ApiResult.ok(portal.overview(AgentContext.agentNo()));
    }

    /**
     * 名下商户列表（只含名称、地区、状态，不含费率与资金）。
     */
    @GetMapping("/merchants")
    @PreAuthorize("hasAuthority('agent:merchant:view')")
    public ApiResult<List<AgentPortalService.MerchantView>> merchants() {
        return ApiResult.ok(portal.merchantViews(AgentContext.agentNo()));
    }

    /**
     * 分佣流水。
     *
     * @param status 分佣状态，可空
     * @param limit  返回条数，1~500
     */
    @GetMapping("/commissions")
    @PreAuthorize("hasAuthority('agent:commission:view')")
    public ApiResult<List<AgentPortalService.CommissionView>> commissions(
            @RequestParam(required = false) Enums.AgentCommissionStatus status,
            @RequestParam(defaultValue = "100") @Min(value = 1, message = "查询条数至少为 1")
            @Max(value = 500, message = "查询条数最多 500") int limit) {
        return ApiResult.ok(portal.commissionViews(AgentContext.agentNo(), status, limit));
    }

    /**
     * 代理钱包余额。
     */
    @GetMapping("/wallet")
    @PreAuthorize("hasAuthority('agent:settle:view')")
    public ApiResult<AgentPortalService.WalletView> wallet() {
        return ApiResult.ok(portal.wallet(AgentContext.agentNo()));
    }

    /**
     * 钱包动账流水。
     *
     * @param limit 返回条数，1~500
     */
    @GetMapping("/wallet-txns")
    @PreAuthorize("hasAuthority('agent:settle:view')")
    public ApiResult<List<AgentWalletTxn>> walletTxns(
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return ApiResult.ok(portal.walletTxnList(AgentContext.agentNo(), limit));
    }

    /**
     * 代理结算单。
     *
     * @param limit 返回条数，1~500
     */
    @GetMapping("/settles")
    @PreAuthorize("hasAuthority('agent:settle:view')")
    public ApiResult<List<AgentSettle>> settles(
            @RequestParam(defaultValue = "50") @Min(1) @Max(500) int limit) {
        return ApiResult.ok(portal.settleList(AgentContext.agentNo(), limit));
    }
}
