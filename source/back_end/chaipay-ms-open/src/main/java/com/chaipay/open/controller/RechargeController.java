package com.chaipay.open.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageResult;
import com.chaipay.open.dto.AccountRechargeConfirmDTO;
import com.chaipay.open.dto.AccountRechargeDTO;
import com.chaipay.open.dto.RechargePageQueryDTO;
import com.chaipay.open.entity.PayRechargeOrder;
import com.chaipay.open.service.RechargeService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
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

    /**
     * 创建充值单，等待买家付款后确认到账。
     *
     * @param request 充值参数
     * @return 充值单
     */
    @PostMapping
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
    public ApiResult<PayRechargeOrder> close(@PathVariable String rechargeNo,
                                             @RequestParam(required = false) String reason) {
        return ApiResult.ok(rechargeService.close(rechargeNo, reason));
    }
}
