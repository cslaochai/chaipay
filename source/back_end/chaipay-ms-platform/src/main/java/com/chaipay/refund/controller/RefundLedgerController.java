package com.chaipay.refund.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageResult;
import com.chaipay.refund.dto.RefundLedgerQuery;
import com.chaipay.refund.service.RefundLedgerService;
import com.chaipay.refund.vo.RefundLedgerRow;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 退款台账：只读，查得到「商户自己退的」和「平台代客退的」两种来源。
 *
 * <p>发起退款不在这里（见 {@link RefundApplyController}），这里是事后查证：
 * 原交易、金额、原因、客服工单、操作人、状态一条时间线看全。
 */
@RestController
@RequestMapping("/api/refunds/ledger")
public class RefundLedgerController {

    private final RefundLedgerService ledger;

    public RefundLedgerController(RefundLedgerService ledger) {
        this.ledger = ledger;
    }

    /**
     * 台账分页。
     *
     * @param query 起止日期、商户号、退款单号、原交易号、状态、来源与页码
     * @return 分页结果
     */
    @GetMapping
    @PreAuthorize("hasAuthority('refund:view')")
    public ApiResult<PageResult<RefundLedgerRow>> page(@ModelAttribute RefundLedgerQuery query) {
        return ApiResult.ok(ledger.page(query));
    }

    /**
     * 页头汇总，条件与列表一致。
     *
     * @param query 起止日期与过滤条件
     * @return total / succeeded / pending / failed
     */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('refund:view')")
    public ApiResult<Map<String, Object>> summary(@ModelAttribute RefundLedgerQuery query) {
        return ApiResult.ok(ledger.summary(query));
    }
}
