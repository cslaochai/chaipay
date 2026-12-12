package com.chaipay.payment.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.repository.RefundRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 退款单列表。退款不是一个按钮，是一张单据：
 * 原交易号、退款金额、手续费冲回、结算金额、失败原因都留在单据上，后续争议举证靠它。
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
        List<Refund> source;
        if (intentNo != null && !intentNo.isBlank()) {
            source = refunds.findByIntentNoOrderByIdAsc(intentNo);
        } else if (merchantNo == null || merchantNo.isBlank()) {
            source = refunds.findAllByOrderByIdDesc();
        } else {
            source = refunds.findByMerchantNoOrderByIdDesc(merchantNo);
        }
        int max = Math.max(1, Math.min(500, limit));
        return ApiResult.ok(source.stream()
                .filter(r -> status == null || status.isBlank() || r.getStatus().name().equalsIgnoreCase(status))
                .limit(max)
                .toList());
    }
}