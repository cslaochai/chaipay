package com.chaipay.payment.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageResult;
import com.chaipay.payment.dto.PaymentConfirmDTO;
import com.chaipay.payment.dto.PaymentPageQuery;
import com.chaipay.payment.dto.PaymentRefundDTO;
import com.chaipay.payment.dto.PaymentRetryDTO;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.payment.vo.DailyBillVO;
import com.chaipay.payment.vo.PaymentDetailVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 支付主流程的运营侧接口：查询、请款、撤销、退款、3DS 确认、异常查证与重试。
 *
 * <p>下单不在这里。交易发起只走开放平台网关 /openapi/chaipay/trade/*，
 * 由验签、幂等和费率取价统一把关，运营台不再保留第二条下单入口。
 */
@Validated
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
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
    @PreAuthorize("hasAuthority('payment:view')")
    public ApiResult<List<PaymentIntent>> list(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "100") @Min(value = 1, message = "查询条数至少为 1")
            @Max(value = 500, message = "查询条数最多 500") int limit) {
        return ApiResult.ok(paymentService.list(merchantNo, status, limit));
    }

    /**
     * 运营台交易列表：服务端分页，带真实总数。
     *
     * @param query 商户、状态、时间窗口、单号关键字与页码
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('payment:view')")
    public ApiResult<PageResult<PaymentIntent>> page(@ModelAttribute PaymentPageQuery query) {
        return ApiResult.ok(paymentService.page(query));
    }

    /**
     * 日对账单：按币种汇总 + 商户前 50 + 当日明细。
     *
     * <p>不再把渠道 CSV 原样丢给页面——运营看不懂，财务也没法核。
     * 数据全部来自本地支付单，口径与「交易」列表一致。
     *
     * @param date 对账日，默认今天
     * @return 结构化对账单
     */
    @GetMapping("/bill")
    @PreAuthorize("hasAnyAuthority('payment:view', 'recon:view')")
    public ApiResult<DailyBillVO> bill(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(paymentService.dailyBill(date == null ? LocalDate.now() : date));
    }

    /**
     * 支付单详情：主单 + 全部尝试 + 全部退款。
     *
     * @param intentNo 支付意图号
     * @return 详情聚合
     */
    @GetMapping("/{intentNo}")
    @PreAuthorize("hasAuthority('payment:view')")
    public ApiResult<PaymentDetailVO> detail(@PathVariable String intentNo) {
        return ApiResult.ok(paymentService.detail(intentNo));
    }

    /** 异常池：超时未知、3DS 超时、授权未请款、退款失败，按滞留时长升序 */
    @GetMapping("/anomalies")
    @PreAuthorize("hasAuthority('anomaly:view')")
    public ApiResult<PaymentService.AnomalyView> anomalies(
            @RequestParam(defaultValue = "24") int hours,
            @RequestParam(required = false) String type) {
        return ApiResult.ok(paymentService.anomalies(hours, type));
    }

    /**
     * 手动请款：授权成功后由商户或运营触发，触发记账并入账。
     *
     * @param intentNo 支付意图号
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/capture")
    @PreAuthorize("hasAuthority('payment:operate')")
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
    @PreAuthorize("hasAuthority('payment:operate')")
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
    @PreAuthorize("hasAuthority('refund:create')")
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
    @PreAuthorize("hasAuthority('payment:operate')")
    public ApiResult<PaymentDetailVO> confirm3ds(@PathVariable String intentNo,
                                                 @Valid @RequestBody PaymentConfirmDTO request) {
        return ApiResult.ok(paymentService.confirm3ds(intentNo, request.approve()));
    }

    /**
     * 3DS 口令回填：收银台把持卡人 OTP 交上来，用原授权号完成挑战并拿最终授权结果。
     *
     * @param intentNo 支付意图号
     * @param request  挑战口令
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/3ds/complete")
    @PreAuthorize("hasAuthority('payment:operate')")
    public ApiResult<PaymentDetailVO> complete3ds(@PathVariable String intentNo,
                                                  @Valid @RequestBody ThreeDsOtpDTO request) {
        return ApiResult.ok(paymentService.complete3ds(intentNo, request.otp()));
    }

    /** 3DS 挑战口令请求体。 */
    public record ThreeDsOtpDTO(
            @NotBlank(message = "请输入挑战口令") String otp) {
    }

    /**
     * 超时未知单的查证：向渠道确认到底扣没扣，再决定补记账还是置失败。
     *
     * @param intentNo 支付意图号
     * @return 最新详情
     */
    @PostMapping("/{intentNo}/resolve-unknown")
    @PreAuthorize("hasAuthority('payment:operate')")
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
    @PreAuthorize("hasAuthority('payment:retry')")
    public ApiResult<PaymentDetailVO> retry(@PathVariable String intentNo,
                                            @Valid @RequestBody(required = false) PaymentRetryDTO request) {
        return ApiResult.ok(paymentService.retry(intentNo, request == null ? null : request.strategy()));
    }
}