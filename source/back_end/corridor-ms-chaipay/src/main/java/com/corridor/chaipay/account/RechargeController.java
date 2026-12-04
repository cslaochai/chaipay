package com.corridor.chaipay.account;

import com.corridor.chaipay.entity.PayRechargeOrder;
import com.corridor.common.ApiResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 充值单接口。confirm 是模拟「银行/渠道回调」的入口：
 * 真实环境这里由网关验签后调用，不会对运营开放。
 */
@RestController
@RequestMapping("/api/chaipay/recharges")
public class RechargeController {

    private final RechargeService rechargeService;

    public RechargeController(RechargeService rechargeService) {
        this.rechargeService = rechargeService;
    }

    @PostMapping
    public ApiResult<PayRechargeOrder> create(@Valid @RequestBody AccountDtos.Recharge request) {
        return ApiResult.ok(rechargeService.create(request.accountNo(), request.amountMinor(), request.channel()));
    }

    @GetMapping
    public ApiResult<List<PayRechargeOrder>> list(@RequestParam(required = false) String accountNo,
                                                  @RequestParam(defaultValue = "30") int limit) {
        return ApiResult.ok(rechargeService.list(accountNo, limit));
    }

    @GetMapping("/{rechargeNo}")
    public ApiResult<PayRechargeOrder> detail(@PathVariable String rechargeNo) {
        return ApiResult.ok(rechargeService.get(rechargeNo));
    }

    @PostMapping("/{rechargeNo}/confirm")
    public ApiResult<PayRechargeOrder> confirm(@PathVariable String rechargeNo,
                                               @Valid @RequestBody AccountDtos.RechargeConfirm request) {
        return ApiResult.ok(rechargeService.confirm(rechargeNo, request.channelTxnNo()));
    }

    @PostMapping("/{rechargeNo}/close")
    public ApiResult<PayRechargeOrder> close(@PathVariable String rechargeNo,
                                             @RequestParam(required = false) String reason) {
        return ApiResult.ok(rechargeService.close(rechargeNo, reason));
    }
}
