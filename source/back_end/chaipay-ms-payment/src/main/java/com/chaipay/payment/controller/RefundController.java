package com.chaipay.payment.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageParam;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.repository.RefundRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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

    /**
     * 退款单分页：运营台列表用，带真实总数。
     *
     * @param merchantNo 商户号，可空
     * @param refundNo   退款单号，精确匹配，可空
     * @param status     状态，可空
     * @param hours      最近多少小时，0 或空表示全部
     * @param param      页码与每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('refund:view')")
    public ApiResult<PageResult<Refund>> page(@RequestParam(required = false) String merchantNo,
                                              @RequestParam(required = false) String refundNo,
                                              @RequestParam(required = false) String intentNo,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) Integer hours,
                                              @ModelAttribute PageParam param) {
        Enums.RefundStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = Enums.RefundStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ApiResult.ok(new PageResult<>(List.of(), 0, param.getPageNum(), param.getPageSize(), 0));
            }
        }
        LocalDateTime since = hours != null && hours > 0
                ? LocalDateTime.now().minusHours(Math.min(hours, 24 * 90))
                : null;
        IPage<Refund> page = refunds.searchPage(merchantNo, parsed, refundNo, intentNo, since, param.toPage());
        return ApiResult.ok(PageResult.of(page));
    }

    /**
     * 退款概览：按同一时间窗口统计总笔数、成功、失败与成功退款金额。
     *
     * @param hours 最近多少小时，0 或空表示全部
     * @return total / succeeded / failed / created / amountMinor
     */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('refund:view')")
    public ApiResult<Map<String, Object>> summary(@RequestParam(required = false) Integer hours) {
        LocalDateTime from = hours != null && hours > 0
                ? LocalDateTime.now().minusHours(Math.min(hours, 24 * 90))
                : LocalDateTime.of(1970, 1, 1, 0, 0);
        return ApiResult.ok(refunds.summary(from));
    }
}