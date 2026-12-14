package com.chaipay.merchant.compliance.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.merchant.compliance.entity.AmlScreening;
import com.chaipay.merchant.compliance.entity.MerchantKyc;
import com.chaipay.merchant.compliance.service.ComplianceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 合规审核台接口：KYC 提交与审核、名单筛查。
 *
 * <p>审核动作挂 merchant:review，查看挂 merchant:view，避免客服岗误操作。
 */
@RestController
@RequestMapping("/api/compliance")
@RequiredArgsConstructor
public class ComplianceController {

    private final ComplianceService service;

    /** 提交 KYC。 */
    @PostMapping("/kyc")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<MerchantKyc> submit(@RequestParam String merchantNo,
                                         @RequestParam(required = false) String merchantName,
                                         @RequestParam(required = false) String bizType,
                                         @RequestParam(required = false) String country,
                                         @RequestParam(defaultValue = "true") boolean docsOk,
                                         @RequestParam(defaultValue = "1") int uboCount) {
        return ApiResult.ok(service.submitKyc(merchantNo, merchantName, bizType, country, docsOk, uboCount));
    }

    /** KYC 列表。 */
    @GetMapping("/kyc")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<List<MerchantKyc>> kyc(@RequestParam(required = false) String status,
                                            @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.listKyc(status, limit));
    }

    /** 审核通过。 */
    @PostMapping("/kyc/{kycNo}/approve")
    @PreAuthorize("hasAuthority('merchant:review')")
    public ApiResult<MerchantKyc> approve(@PathVariable String kycNo,
                                          @RequestParam(defaultValue = "MEDIUM") String riskLevel,
                                          @RequestParam(required = false) String remark,
                                          Authentication auth) {
        return ApiResult.ok(service.reviewKyc(kycNo, true, riskLevel, remark, auth == null ? null : auth.getName()));
    }

    /** 审核驳回。 */
    @PostMapping("/kyc/{kycNo}/reject")
    @PreAuthorize("hasAuthority('merchant:review')")
    public ApiResult<MerchantKyc> reject(@PathVariable String kycNo,
                                         @RequestParam String remark,
                                         Authentication auth) {
        return ApiResult.ok(service.reviewKyc(kycNo, false, null, remark, auth == null ? null : auth.getName()));
    }

    /** 名单筛查。 */
    @PostMapping("/screen")
    @PreAuthorize("hasAuthority('merchant:review')")
    public ApiResult<List<AmlScreening>> screen(@RequestParam(defaultValue = "MERCHANT") String subjectType,
                                                @RequestParam String subjectRef,
                                                @RequestParam(required = false) String subjectName) {
        return ApiResult.ok(service.screen(subjectType, subjectRef, subjectName));
    }

    /** 筛查记录。 */
    @GetMapping("/screenings")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<List<AmlScreening>> screenings(@RequestParam(required = false) String status,
                                                    @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.listScreenings(status, limit));
    }
}