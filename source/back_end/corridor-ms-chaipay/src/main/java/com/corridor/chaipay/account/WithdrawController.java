package com.corridor.chaipay.account;

import com.corridor.chaipay.entity.PayWithdrawOrder;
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

@RestController
@RequestMapping("/api/chaipay/withdraws")
public class WithdrawController {

    private final WithdrawService withdrawService;

    public WithdrawController(WithdrawService withdrawService) {
        this.withdrawService = withdrawService;
    }

    @PostMapping
    public ApiResult<PayWithdrawOrder> apply(@Valid @RequestBody AccountDtos.Withdraw request) {
        return ApiResult.ok(withdrawService.apply(request.accountNo(), request.amountMinor(),
                request.bankCardNo()));
    }

    @GetMapping
    public ApiResult<List<PayWithdrawOrder>> list(@RequestParam(required = false) String accountNo,
                                                  @RequestParam(defaultValue = "30") int limit) {
        return ApiResult.ok(withdrawService.list(accountNo, limit));
    }

    @GetMapping("/{withdrawNo}")
    public ApiResult<PayWithdrawOrder> detail(@PathVariable String withdrawNo) {
        return ApiResult.ok(withdrawService.get(withdrawNo));
    }

    /** 模拟银行受理，状态 APPLIED → PROCESSING */
    @PostMapping("/{withdrawNo}/processing")
    public ApiResult<PayWithdrawOrder> processing(@PathVariable String withdrawNo) {
        return ApiResult.ok(withdrawService.processing(withdrawNo));
    }

    /** 模拟银行出款成功 */
    @PostMapping("/{withdrawNo}/settle")
    public ApiResult<PayWithdrawOrder> settle(@PathVariable String withdrawNo) {
        return ApiResult.ok(withdrawService.settle(withdrawNo));
    }

    /** 模拟银行退票，本金与手续费回退 */
    @PostMapping("/{withdrawNo}/fail")
    public ApiResult<PayWithdrawOrder> fail(@PathVariable String withdrawNo,
                                            @RequestParam(required = false) String reason) {
        return ApiResult.ok(withdrawService.fail(withdrawNo, reason));
    }
}
