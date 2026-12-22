package com.chaipay.refund.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.refund.dto.RefundApplyDTO;
import com.chaipay.refund.service.RefundApplyService;
import com.chaipay.refund.vo.RefundApplyVO;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 代客退款入口：挂在交易上，不单独立一张「随便退」的页面。
 *
 * <p>权限只给客服与运营（refund:create），财务与平台管理员都没有这个按钮；
 * 超过复核线的单子转资金复核（refund:approve），同一张单不能自己提自己批。
 */
@RestController
@RequestMapping("/api/refunds")
public class RefundApplyController {

    private final RefundApplyService refundApplyService;

    public RefundApplyController(RefundApplyService refundApplyService) {
        this.refundApplyService = refundApplyService;
    }

    /**
     * 发起代客退款。
     *
     * @param form           原交易号、金额、原因、客服工单号
     * @param authentication 当前登录人，落成退款单的操作人
     * @return 退款单号与去向（直接成功 / 转审批）
     */
    @PostMapping("/apply")
    @PreAuthorize("hasAuthority('refund:create')")
    public ApiResult<RefundApplyVO> apply(@Valid @RequestBody RefundApplyDTO form,
                                          Authentication authentication) {
        return ApiResult.ok(refundApplyService.apply(form, authentication.getName()));
    }
}
