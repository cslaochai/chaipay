package com.chaipay.merchant.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.merchant.dto.MerchantCreateDTO;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.service.MerchantService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 商户管理接口：进件、列表、详情、状态与费率维护。
 */
@Validated
@RestController
@RequestMapping("/api/merchants")
public class MerchantController {

    private final MerchantService service;

    public MerchantController(MerchantService service) {
        this.service = service;
    }

    /**
     * 商户进件。
     *
     * @param request 进件参数
     * @return 新建的商户
     */
    @PostMapping
    public ApiResult<Merchant> onboard(@Valid @RequestBody MerchantCreateDTO request) {
        return ApiResult.ok(service.onboard(new MerchantService.CreateMerchantCommand(
                request.name(), request.country(), request.settlementCurrency(),
                request.mcc(), request.feeRateBps(), request.fixedFeeMinor(), request.riskLevel())));
    }

    /**
     * 商户列表，新进件的排前面。
     *
     * @return 商户列表
     */
    @GetMapping
    public ApiResult<List<Merchant>> list() {
        return ApiResult.ok(service.list());
    }

    /**
     * 商户详情。
     *
     * @param merchantNo 商户号
     * @return 商户信息
     */
    @GetMapping("/{merchantNo}")
    public ApiResult<Merchant> detail(@PathVariable String merchantNo) {
        return ApiResult.ok(service.require(merchantNo));
    }

    /**
     * 变更商户状态。
     *
     * @param merchantNo 商户号
     * @param status     目标状态：ACTIVE / SUSPENDED / CLOSED
     * @return 更新后的商户
     */
    @PatchMapping("/{merchantNo}/status")
    public ApiResult<Merchant> updateStatus(@PathVariable String merchantNo,
                                            @RequestParam @NotBlank(message = "请选择商户状态") String status) {
        return ApiResult.ok(service.updateStatus(merchantNo, status));
    }

    /**
     * 调整商户费率。
     *
     * @param merchantNo    商户号
     * @param feeRateBps    手续费万分比，0~10000
     * @param fixedFeeMinor 每笔固定手续费，默认 0
     * @return 更新后的商户
     */
    @PatchMapping("/{merchantNo}/fee")
    public ApiResult<Merchant> updateFee(@PathVariable String merchantNo,
                                         @RequestParam @Min(value = 0, message = "费率不能小于 0")
                                         @Max(value = 10000, message = "费率不能超过 10000 bps（100%）") int feeRateBps,
                                         @RequestParam(defaultValue = "0")
                                         @Min(value = 0, message = "固定手续费不能小于 0") long fixedFeeMinor) {
        return ApiResult.ok(service.updateFee(merchantNo, feeRateBps, fixedFeeMinor));
    }
}