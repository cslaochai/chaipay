package com.chaipay.payment.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.payment.dto.CreatePaymentDTO;
import com.chaipay.payment.dto.PaymentConfirmDTO;
import com.chaipay.payment.dto.PaymentRefundDTO;
import com.chaipay.payment.dto.PaymentRetryDTO;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.payment.vo.PaymentDetailVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 支付主流程接口：下单、查询、请款、撤销、退款、3DS 确认、异常查证与重试。
 */
@Validated
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** 下单。Idempotency-Key 可由商户自带；不传则退化为按订单号幂等 */
    @PostMapping
    public ApiResult<PaymentDetailVO> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreatePaymentDTO request) {
        return ApiResult.ok(paymentService.create(request, idempotencyKey));
    }

    /**
     * 支付单列表，支持按商户号与状态过滤。
     *
     * @param merchantNo 商户号，可空
     * @param status     支付状态，可空
     * @param limit      返回条数，1~500
     * @return 支付单列表
     */
    @GetMapping
    public ApiResult<List<PaymentIntent>> list(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "100") @Min(value = 1, message = "查询条数至少为 1")
            @Max(value = 500, message = "查询条数最多 500") int limit) {
        return ApiResult.ok(paymentService.list(merchantNo, status, limit));
    }

    /**
     * 支付单详情：主单 + 全部尝试 + 全部退款。
     *
     * @param intentNo 支付意图号
     * @return 详情聚合
     */
    @GetMapping("/{intentNo}")
    public ApiResult<PaymentDetailVO> detail(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.detail(intentNo));
    }

    /** 异常池：超时未知、3DS 超时、授权未请款、退款失败，按持续时长倒序 */
    @GetMapping("/anomalies")
    public ApiResult<List<PaymentService.AnomalyRow>> anomalies(
            @RequestParam(defaultValue = "24") int hours) {
        return ApiResult.ok(paymentService.anomalies(hours));
    }

    /**
     * 手动请款：授权成功后由商户或运营触发，触发记账并入账。
     *
     * @param intentNo 支付意图号
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/capture")
    public ApiResult<PaymentDetailVO> capture(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.capture(intentNo));
    }

    /**
     * 撤销：只能撤未请款的单，已请款只能走退款。
     *
     * @param intentNo 支付意图号
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/cancel")
    public ApiResult<PaymentDetailVO> cancel(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.cancel(intentNo));
    }

    /**
     * 发起退款，支持部分退款，手续费按比例冲回。
     *
     * @param intentNo 支付意图号
     * @param request  退款金额与原因
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/refund")
    public ApiResult<PaymentDetailVO> refund(@PathVariable String intentNo,
                                             @Valid @RequestBody PaymentRefundDTO request) {
        return ApiResult.ok(paymentService.refund(intentNo, request.amountMinor(), request.reason()));
    }

    /**
     * 3DS 验证结果回填：通过则继续授权，拒绝则置失败。
     *
     * @param intentNo 支付意图号
     * @param request  持卡人验证结果
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/confirm-3ds")
    public ApiResult<PaymentDetailVO> confirm3ds(@PathVariable String intentNo,
                                                 @Valid @RequestBody PaymentConfirmDTO request) {
        return ApiResult.ok(paymentService.confirm3ds(intentNo, request.approve()));
    }

    /**
     * 超时未知单的查证：向渠道确认到底扣没扣，再决定补记账还是置失败。
     *
     * @param intentNo 支付意图号
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/resolve-unknown")
    public ApiResult<PaymentDetailVO> resolveUnknown(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.resolveUnknown(intentNo));
    }

    /**
     * 失败重试：只新增一次尝试，intentNo 不变；存在未决状态时禁止重试。
     *
     * @param intentNo 支付意图号
     * @param request  路由策略，可空
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/retry")
    public ApiResult<PaymentDetailVO> retry(@PathVariable String intentNo,
                                            @Valid @RequestBody(required = false) PaymentRetryDTO request) {
        return ApiResult.ok(paymentService.retry(intentNo, request == null ? null : request.strategy()));
    }
}
