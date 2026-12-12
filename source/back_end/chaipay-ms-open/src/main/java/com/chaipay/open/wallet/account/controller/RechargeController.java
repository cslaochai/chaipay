package com.chaipay.open.wallet.account.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageResult;
import com.chaipay.open.wallet.account.dto.AccountRechargeConfirmDTO;
import com.chaipay.open.wallet.account.dto.AccountRechargeDTO;
import com.chaipay.open.wallet.account.dto.RechargePageQueryDTO;
import com.chaipay.open.wallet.account.entity.PayRechargeOrder;
import com.chaipay.open.wallet.account.service.RechargeService;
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

/**
 * 充值单：运营台代客发起充值、确认到账、关闭。
 *
 * <p>confirm 在真实环境由渠道回调触发，这里保留人工确认是为了联调和补偿；
 * 它记账户流水、改余额，所以和发起充值共用 account:operate，不额外放宽。
 */
@RestController
@RequestMapping("/api/chaipay/recharges")
public class RechargeController {

    private final RechargeService rechargeService;

    public RechargeController(RechargeService rechargeService) {
        this.rechargeService = rechargeService;
    }

    /**
     * 创建充值单，等待买家付款后确认到账。
     *
     * @param request 充值参数
     * @return 充值单
     */
    @PostMapping
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayRechargeOrder> create(@Valid @RequestBody AccountRechargeDTO request) {
        return ApiResult.ok(rechargeService.create(request.accountNo(), request.amountMinor(), request.channel()));
    }

    /**
     * 充值单分页查询。
     *
     * @param query 分页与筛选条件
     * @return 充值单分页结果
     */
    @GetMapping
    @PreAuthorize("hasAuthority('account:view')")
    public ApiResult<PageResult<PayRechargeOrder>> list(@ModelAttribute RechargePageQueryDTO query) {
        return ApiResult.ok(rechargeService.list(query));
    }

    /**
     * 充值单详情。
     *
     * @param rechargeNo 充值单号
     * @return 充值单
     */
    @GetMapping("/{rechargeNo}")
    @PreAuthorize("hasAuthority('account:view')")
    public ApiResult<PayRechargeOrder> detail(@PathVariable String rechargeNo) {
        return ApiResult.ok(rechargeService.get(rechargeNo));
    }

    /**
     * 确认到账：仅已支付状态可确认，确认后余额增加并记入账本。
     *
     * @param rechargeNo 充值单号
     * @param request    渠道回执信息
     * @return 充值单
     */
    @PostMapping("/{rechargeNo}/confirm")
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayRechargeOrder> confirm(@PathVariable String rechargeNo,
                                               @Valid @RequestBody AccountRechargeConfirmDTO request) {
        return ApiResult.ok(rechargeService.confirm(rechargeNo, request.channelTxnNo()));
    }

    /**
     * 关闭未支付的充值单。
     *
     * @param rechargeNo 充值单号
     * @param request    关闭原因
     * @return 充值单
     */
    @PostMapping("/{rechargeNo}/close")
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayRechargeOrder> close(@PathVariable String rechargeNo,
                                             @RequestParam(required = false) String reason) {
        return ApiResult.ok(rechargeService.close(rechargeNo, reason));
    }
}