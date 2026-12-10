package com.chaipay.merchant;

import com.chaipay.common.ApiResult;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/merchants")
public class MerchantController {

    private final MerchantService service;

    public MerchantController(MerchantService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResult<Merchant> onboard(@RequestBody CreateMerchantRequest request) {
        return ApiResult.ok(service.onboard(new MerchantService.CreateMerchantCommand(
                request.name(), request.country(), request.settlementCurrency(),
                request.mcc(), request.feeRateBps(), request.fixedFeeMinor(), request.riskLevel())));
    }

    @GetMapping
    public ApiResult<List<Merchant>> list() {
        return ApiResult.ok(service.list());
    }

    @GetMapping("/{merchantNo}")
    public ApiResult<Merchant> detail(@PathVariable String merchantNo) {
        return ApiResult.ok(service.require(merchantNo));
    }

    @PatchMapping("/{merchantNo}/status")
    public ApiResult<Merchant> updateStatus(@PathVariable String merchantNo,
                                            @RequestParam String status) {
        return ApiResult.ok(service.updateStatus(merchantNo, status));
    }

    @PatchMapping("/{merchantNo}/fee")
    public ApiResult<Merchant> updateFee(@PathVariable String merchantNo,
                                         @RequestParam int feeRateBps,
                                         @RequestParam(defaultValue = "0") long fixedFeeMinor) {
        return ApiResult.ok(service.updateFee(merchantNo, feeRateBps, fixedFeeMinor));
    }

    public record CreateMerchantRequest(
            @NotBlank String name,
            @NotBlank String country,
            @NotBlank String settlementCurrency,
            String mcc,
            @Min(0) int feeRateBps,
            @Min(0) long fixedFeeMinor,
            String riskLevel) {
    }
}
