package com.chaipay.payment;

import com.chaipay.common.ApiResult;
import com.chaipay.payment.dto.CreatePaymentRequest;
import com.chaipay.payment.dto.PaymentDetail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** 下单。Idempotency-Key 可由商户自带；不传则退化为按订单号幂等 */
    @PostMapping
    public ApiResult<PaymentDetail> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {
        return ApiResult.ok(paymentService.create(request, idempotencyKey));
    }

    @GetMapping
    public ApiResult<List<PaymentIntent>> list(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(paymentService.list(merchantNo, status, limit));
    }

    @GetMapping("/{intentNo}")
    public ApiResult<PaymentDetail> detail(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.detail(intentNo));
    }

    /** 异常池：超时未知、3DS 超时、授权未请款、退款失败，按持续时长倒序 */
    @GetMapping("/anomalies")
    public ApiResult<List<PaymentService.AnomalyRow>> anomalies(
            @RequestParam(defaultValue = "24") int hours) {
        return ApiResult.ok(paymentService.anomalies(hours));
    }

    @PostMapping("/{intentNo}/capture")
    public ApiResult<PaymentDetail> capture(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.capture(intentNo));
    }

    @PostMapping("/{intentNo}/cancel")
    public ApiResult<PaymentDetail> cancel(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.cancel(intentNo));
    }

    @PostMapping("/{intentNo}/refund")
    public ApiResult<PaymentDetail> refund(@PathVariable String intentNo,
                                           @Valid @RequestBody RefundRequest request) {
        return ApiResult.ok(paymentService.refund(intentNo, request.amountMinor(), request.reason()));
    }

    @PostMapping("/{intentNo}/confirm-3ds")
    public ApiResult<PaymentDetail> confirm3ds(@PathVariable String intentNo,
                                               @RequestBody ConfirmRequest request) {
        return ApiResult.ok(paymentService.confirm3ds(intentNo, request.approve()));
    }

    @PostMapping("/{intentNo}/resolve-unknown")
    public ApiResult<PaymentDetail> resolveUnknown(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.resolveUnknown(intentNo));
    }

    @PostMapping("/{intentNo}/retry")
    public ApiResult<PaymentDetail> retry(@PathVariable String intentNo,
                                          @RequestBody(required = false) RetryRequest request) {
        return ApiResult.ok(paymentService.retry(intentNo, request == null ? null : request.strategy()));
    }

    public record RefundRequest(@Min(1) long amountMinor, String reason) {
    }

    public record ConfirmRequest(boolean approve) {
    }

    public record RetryRequest(String strategy) {
    }
}
