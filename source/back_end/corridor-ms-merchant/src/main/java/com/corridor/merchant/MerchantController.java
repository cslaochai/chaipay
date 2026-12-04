package com.corridor.merchant;

import com.corridor.common.ApiResult;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
