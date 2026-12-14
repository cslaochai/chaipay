package com.chaipay.settlement.subscription.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.settlement.subscription.entity.SubCharge;
import com.chaipay.settlement.subscription.entity.SubMandate;
import com.chaipay.settlement.subscription.entity.SubPlan;
import com.chaipay.settlement.subscription.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 订阅代扣接口：建套餐、签约、暂停/恢复/解约、查扣款、手工跑一次。
 *
 * <p>写操作挂 settlement:run，查询挂 settlement:view，和清算域共用一套权限。
 */
@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService service;

    /** 建套餐。 */
    @PostMapping("/plans")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<SubPlan> createPlan(@RequestParam String merchantNo,
                                         @RequestParam String planName,
                                         @RequestParam long amountMinor,
                                         @RequestParam(defaultValue = "CNY") String currency,
                                         @RequestParam(defaultValue = "MONTH") String periodUnit,
                                         @RequestParam(defaultValue = "1") int periodCount,
                                         @RequestParam(defaultValue = "0") int trialDays) {
        return ApiResult.ok(service.createPlan(merchantNo, planName, amountMinor, currency,
                periodUnit, periodCount, trialDays));
    }

    /** 套餐列表。 */
    @GetMapping("/plans")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SubPlan>> plans(@RequestParam(defaultValue = "50") int limit) {
        return ApiResult.ok(service.listPlans(limit));
    }

    /** 签约。 */
    @PostMapping("/mandates")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<SubMandate> subscribe(@RequestParam String planNo,
                                           @RequestParam String customerRef,
                                           @RequestParam(defaultValue = "CARD") String payMethod) {
        return ApiResult.ok(service.subscribe(planNo, customerRef, payMethod));
    }

    /** 授权列表。 */
    @GetMapping("/mandates")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SubMandate>> mandates(@RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.listMandates(limit));
    }

    /** 暂停 / 恢复 / 解约。 */
    @PostMapping("/mandates/{mandateNo}/{action}")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<SubMandate> change(@PathVariable String mandateNo, @PathVariable String action) {
        return ApiResult.ok(service.changeStatus(mandateNo, action));
    }

    /** 扣款记录。 */
    @GetMapping("/charges")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SubCharge>> charges(@RequestParam(required = false) String mandateNo,
                                              @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.listCharges(mandateNo, limit));
    }

    /** 手工跑一次到期扣款。 */
    @PostMapping("/run")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<SubscriptionService.BillResult> run(@RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.billDue(limit));
    }
}