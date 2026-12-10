package com.chaipay.settlement;

import com.chaipay.common.ApiResult;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/settlements")
public class SettlementController {

    private final SettlementService service;
    private final PayoutService payoutService;

    public SettlementController(SettlementService service, PayoutService payoutService) {
        this.service = service;
        this.payoutService = payoutService;
    }

    /** 跑清算批：默认 T+1，即结算日 = 今天；实际可结范围由结算政策决定 */
    @PostMapping("/run")
    public ApiResult<List<SettlementBatch>> run(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(service.run(date == null ? LocalDate.now() : date));
    }

    @GetMapping
    public ApiResult<List<SettlementBatch>> list() {
        return ApiResult.ok(service.list());
    }

    @GetMapping("/{batchNo}/items")
    public ApiResult<List<SettlementItem>> items(@PathVariable String batchNo) {
        return ApiResult.ok(service.itemsOf(batchNo));
    }

    /** 待打款：按商户 + 币种列出待结算余额 */
    @GetMapping("/payables")
    public ApiResult<List<SettlementService.PayableRow>> payables() {
        return ApiResult.ok(service.payables());
    }

    /** 结算单：批次下按商户拆分的应收应付 */
    @GetMapping("/statements")
    public ApiResult<List<SettlementService.StatementRow>> statements() {
        return ApiResult.ok(service.statements());
    }

    @GetMapping("/payouts")
    public ApiResult<List<SettlementService.PayoutRow>> payouts() {
        return ApiResult.ok(service.payouts());
    }

    /** 旧口径：一步打款（生成即扣账），保留给脚本与联调 */
    @PostMapping("/payout")
    public ApiResult<SettlementService.PayoutResult> payout(@RequestParam String merchantNo,
                                                            @RequestParam String currency) {
        return ApiResult.ok(service.payout(merchantNo, currency));
    }

    /* ---------------- 出款单：生成 → 提交 → 回执 / 退票 ---------------- */

    @GetMapping("/payout-orders")
    public ApiResult<List<SettlementPayout>> payoutOrders() {
        return ApiResult.ok(payoutService.list());
    }

    @GetMapping("/payout-orders/{payoutNo}/items")
    public ApiResult<List<PayoutItem>> payoutOrderItems(@PathVariable String payoutNo) {
        return ApiResult.ok(payoutService.items(payoutNo));
    }

    @PostMapping("/payout-orders")
    public ApiResult<SettlementPayout> createPayout(@RequestParam String merchantNo,
                                                    @RequestParam String currency) {
        return ApiResult.ok(payoutService.create(merchantNo, currency));
    }

    @PostMapping("/payout-orders/{payoutNo}/submit")
    public ApiResult<SettlementPayout> submitPayout(@PathVariable String payoutNo) {
        return ApiResult.ok(payoutService.submit(payoutNo));
    }

    @PostMapping("/payout-orders/{payoutNo}/complete")
    public ApiResult<SettlementPayout> completePayout(@PathVariable String payoutNo) {
        return ApiResult.ok(payoutService.complete(payoutNo));
    }

    @PostMapping("/payout-orders/{payoutNo}/fail")
    public ApiResult<SettlementPayout> failPayout(@PathVariable String payoutNo,
                                                  @RequestParam(required = false) String reason) {
        return ApiResult.ok(payoutService.reverse(payoutNo, SettlementPayout.FAILED, reason));
    }

    @PostMapping("/payout-orders/{payoutNo}/return")
    public ApiResult<SettlementPayout> returnPayout(@PathVariable String payoutNo,
                                                    @RequestParam(required = false) String reason) {
        return ApiResult.ok(payoutService.reverse(payoutNo, SettlementPayout.RETURNED, reason));
    }

    /** 结算文件：带 BOM，Excel 直接打开不乱码 */
    @GetMapping("/payout-orders/{payoutNo}/file")
    public ResponseEntity<byte[]> payoutFile(@PathVariable String payoutNo) {
        String csv = payoutService.csv(payoutNo);
        byte[] body = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + payoutNo + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    /* ---------------- 结算政策 ---------------- */

    @GetMapping("/schedules")
    public ApiResult<List<PayoutSchedule>> schedules() {
        return ApiResult.ok(payoutService.schedules());
    }

    @PostMapping("/schedules")
    public ApiResult<PayoutSchedule> saveSchedule(@RequestParam(required = false) String scheduleNo,
                                                  @RequestParam(required = false) String scope,
                                                  @RequestParam(required = false) String scopeRef,
                                                  @RequestParam(required = false) String cycleType,
                                                  @RequestParam(required = false) String cutoffTime,
                                                  @RequestParam(defaultValue = "0") long minAmountMinor,
                                                  @RequestParam(required = false) String currency,
                                                  @RequestParam(required = false) String holidayRule) {
        return ApiResult.ok(payoutService.saveSchedule(scheduleNo, scope, scopeRef, cycleType,
                cutoffTime, minAmountMinor, currency, holidayRule));
    }

    @PostMapping("/schedules/{scheduleNo}/toggle")
    public ApiResult<PayoutSchedule> toggleSchedule(@PathVariable String scheduleNo) {
        return ApiResult.ok(payoutService.toggleSchedule(scheduleNo));
    }
}
