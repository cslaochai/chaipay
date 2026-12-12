package com.chaipay.open.wallet.account.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageResult;
import com.chaipay.open.wallet.account.dto.AccountWithdrawDTO;
import com.chaipay.open.wallet.account.dto.WithdrawPageQueryDTO;
import com.chaipay.open.wallet.account.entity.PayWithdrawOrder;
import com.chaipay.open.wallet.account.service.WithdrawService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/chaipay/withdraws")
/**
 * 提现接口：申请与查询，外加模拟银行受理 / 成功 / 退票三个状态推进。
 */
public class WithdrawController {

    private final WithdrawService withdrawService;

    public WithdrawController(WithdrawService withdrawService) {
        this.withdrawService = withdrawService;
    }

    /**
     * 提现申请：校验余额与限额后冻结资金并生成出款单。
     *
     * @param request 提现参数
     * @return 出款单
     */
    @PostMapping
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayWithdrawOrder> apply(@Valid @RequestBody AccountWithdrawDTO request) {
        return ApiResult.ok(withdrawService.apply(request.accountNo(), request.amountMinor(),
                request.bankCardNo()));
    }

    /**
     * 出款单分页查询。
     *
     * @param query 分页与筛选条件
     * @return 出款单分页结果
     */
    @GetMapping
    @PreAuthorize("hasAuthority('account:view')")
    public ApiResult<PageResult<PayWithdrawOrder>> list(@ModelAttribute WithdrawPageQueryDTO query) {
        return ApiResult.ok(withdrawService.list(query));
    }

    /**
     * 出款单详情。
     *
     * @param withdrawNo 出款单号
     * @return 出款单
     */
    @GetMapping("/{withdrawNo}")
    @PreAuthorize("hasAuthority('account:view')")
    public ApiResult<PayWithdrawOrder> detail(@PathVariable String withdrawNo) {
        return ApiResult.ok(withdrawService.get(withdrawNo));
    }

    /** 模拟银行受理，状态 APPLIED → PROCESSING */
    @PostMapping("/{withdrawNo}/processing")
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayWithdrawOrder> processing(@PathVariable String withdrawNo) {
        return ApiResult.ok(withdrawService.processing(withdrawNo));
    }

    /** 模拟银行出款成功 */
    @PostMapping("/{withdrawNo}/settle")
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayWithdrawOrder> settle(@PathVariable String withdrawNo) {
        return ApiResult.ok(withdrawService.settle(withdrawNo));
    }

    /** 模拟银行退票，本金与手续费回退 */
    /**
     * 模拟银行退票：本金与手续费原路退回，解冻后回到可用余额。
     *
     * @param withdrawNo 出款单号
     * @param request    退票原因
     * @return 出款单
     */
    @PostMapping("/{withdrawNo}/fail")
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayWithdrawOrder> fail(@PathVariable String withdrawNo,
                                            @RequestParam(required = false) String reason) {
        return ApiResult.ok(withdrawService.fail(withdrawNo, reason));
    }
}