package com.chaipay.payment.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.repository.RefundRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 退款单的按单查询：交易详情里看「这一笔退了几次」、商户页看「这家退了多少」。
 *
 * <p>运营台的退款台账不在这里——那是一张合并了商户自主退款的联合视图，
 * 归 platform 域的 /api/refunds/ledger（com.chaipay.refund）。
 */
@RestController
@RequestMapping("/api/refunds")
public class RefundController {

    private final RefundRepository refunds;

    public RefundController(RefundRepository refunds) {
        this.refunds = refunds;
    }

    /**
     * 退款单列表，可按商户号、原交易号与状态过滤。
     *
     * @param merchantNo 商户号，可空
     * @param intentNo   原交易号，可空；交易详情里看这张单的退款记录就靠它
     * @param status     退款状态，可空
     * @param limit      返回条数，1~500
     * @return 退款单列表
     */
    @GetMapping
    @PreAuthorize("hasAuthority('refund:view')")
    public ApiResult<List<Refund>> list(@RequestParam(required = false) String merchantNo,
                                        @RequestParam(required = false) String intentNo,
                                        @RequestParam(required = false) String status,
                                        @RequestParam(defaultValue = "100") int limit) {
        int max = Math.max(1, Math.min(500, limit));
        if (intentNo != null && !intentNo.isBlank()) {
            return ApiResult.ok(refunds.findByIntentNoOrderByIdAsc(intentNo));
        }
        Enums.RefundStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = Enums.RefundStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ApiResult.ok(List.of());
            }
        }
        return ApiResult.ok(refunds.findRecent(merchantNo, parsed, max));
    }
}
