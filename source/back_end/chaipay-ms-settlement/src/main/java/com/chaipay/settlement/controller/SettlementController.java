package com.chaipay.settlement.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.settlement.dto.PayoutReviewDTO;
import com.chaipay.settlement.entity.PayoutApproval;
import com.chaipay.settlement.entity.PayoutItem;
import com.chaipay.settlement.entity.PayoutSchedule;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.entity.SettlementItem;
import com.chaipay.settlement.entity.SettlementPayout;
import com.chaipay.settlement.service.PayoutService;
import com.chaipay.settlement.service.SettlementService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

@Validated
@RestController
@RequestMapping("/api/settlements")
/**
 * 结算接口：跑清算批、看待打款与结算单，以及打款单的全生命周期（创建、提交、成功、失败、退票）。
 */
public class SettlementController {

    private final SettlementService service;
    private final PayoutService payoutService;

    public SettlementController(SettlementService service, PayoutService payoutService) {
        this.service = service;
        this.payoutService = payoutService;
    }

    /** 跑清算批：默认 T+1，即结算日 = 今天；实际可结范围由结算政策决定 */
    @PostMapping("/run")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<List<SettlementBatch>> run(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(service.run(date == null ? LocalDate.now() : date));
    }

    /**
     * 手动推进一个批次：停在 CONFIRMED / BANK_CREDITED 的批次可以点这里重试。
     *
     * @param batchNo 批次号
     * @return 推进后的批次
     */
    @PostMapping("/{batchNo}/advance")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<SettlementBatch> advance(@PathVariable String batchNo) {
        return ApiResult.ok(service.advance(batchNo));
    }

    /**
     * 清算批次列表，按结算日倒序，服务端分页。
     *
     * @param pageNum  页码，从 1 开始
     * @param pageSize 每页条数，默认 20
     * @return 分页结果
     */
    @GetMapping
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<PageResult<SettlementBatch>> list(@RequestParam(defaultValue = "1") int pageNum,
                                                       @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(service.page(pageNum, pageSize));
    }

    /**
     * 单个批次，深链与抽屉用。
     *
     * @param batchNo 批次号
     * @return 批次
     */
    @GetMapping("/{batchNo}")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<SettlementBatch> batch(@PathVariable String batchNo) {
        return ApiResult.ok(service.requireBatch(batchNo));
    }

    /**
     * 批次明细：该批次下逐笔可结算交易。
     *
     * @param batchNo 批次号
     * @return 批次明细
     */
    @GetMapping("/{batchNo}/items")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SettlementItem>> items(@PathVariable String batchNo) {
        return ApiResult.ok(service.itemsOf(batchNo));
    }

    /** 待打款：按商户 + 币种列出待结算余额，服务端分页 */
    @GetMapping("/payables")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<PageResult<SettlementService.PayableRow>> payables(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(service.payablePage(keyword, pageNum, pageSize));
    }

    /** 结算单：批次下按商户拆分的应收应付 */
    @GetMapping("/statements")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SettlementService.StatementRow>> statements() {
        return ApiResult.ok(service.statements());
    }

    /**
     * 结算单分页：库内分组后切页，total 是分组总行数。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/statements/page")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<com.chaipay.common.base.PageResult<SettlementService.StatementRow>> statementsPage(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.statementsPage(keyword, pageNum, pageSize));
    }

    /**
     * 打款记录分页：账本借方向按页取。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/payouts/page")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<com.chaipay.common.base.PageResult<SettlementService.PayoutRow>> payoutsPage(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.payoutsPage(pageNum, pageSize));
    }

    /**
     * 打款流水：已打款记录按商户汇总。
     *
     * @return 打款行
     */
    @GetMapping("/payouts")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SettlementService.PayoutRow>> payouts() {
        return ApiResult.ok(service.payouts());
    }

    /** 旧口径：一步打款（生成即扣账），保留给脚本与联调 */
    @PostMapping("/payout")
    @PreAuthorize("hasAuthority('settlement:payout')")
    public ApiResult<SettlementService.PayoutResult> payout(@RequestParam @NotBlank(message = "商户号不能为空") String merchantNo,
                                                            @RequestParam @NotBlank(message = "结算币种不能为空")
                                                            @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String currency) {
        return ApiResult.ok(service.payout(merchantNo, currency));
    }

    /* ---------------- 出款单：生成 → 提交 → 回执 / 退票 ---------------- */

    /**
     * 打款单列表，按创建时间倒序。
     *
     * @return 打款单列表
     */
    @GetMapping("/payout-orders")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SettlementPayout>> payoutOrders() {
        return ApiResult.ok(payoutService.list());
    }

    /**
     * 打款单明细：本次打款覆盖的各笔结算单。
     *
     * @param payoutNo 打款单号
     * @return 打款明细
     */
    @GetMapping("/payout-orders/{payoutNo}/items")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<PayoutItem>> payoutOrderItems(@PathVariable String payoutNo) {
        return ApiResult.ok(payoutService.items(payoutNo));
    }

    /**
     * 创建打款单：把商户可用结算余额锁定成本单，尚未出款。
     *
     * @param merchantNo 商户号
     * @param currency   币种
     * @return 打款单
     */
    @PostMapping("/payout-orders")
    @PreAuthorize("hasAuthority('settlement:payout')")
    public ApiResult<SettlementPayout> createPayout(@RequestParam @NotBlank(message = "商户号不能为空") String merchantNo,
                                                    @RequestParam @NotBlank(message = "结算币种不能为空")
                                                    @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String currency) {
        return ApiResult.ok(payoutService.create(merchantNo, currency));
    }

    /**
     * 提交复核：状态 CALCULATED / REJECTED → PENDING_APPROVAL，钱不动，等复核岗签字。
     *
     * @param payoutNo  打款单号
     * @param principal 当前登录人，记为提交人
     * @return 打款单
     */
    @PostMapping("/payout-orders/{payoutNo}/submit")
    @PreAuthorize("hasAuthority('settlement:payout')")
    public ApiResult<SettlementPayout> submitPayout(@PathVariable String payoutNo, Principal principal) {
        return ApiResult.ok(payoutService.submit(payoutNo, operator(principal)));
    }

    /**
     * 复核通过：PENDING_APPROVAL → SUBMITTED，此刻才记账、出银行回执。
     *
     * @param payoutNo  打款单号
     * @param request   复核意见，可空
     * @param principal 复核人，不能与提交人相同
     * @return 打款单
     */
    @PostMapping("/payout-orders/{payoutNo}/approve")
    @PreAuthorize("hasAuthority('settlement:approve')")
    public ApiResult<SettlementPayout> approvePayout(@PathVariable String payoutNo,
                                                     @RequestBody(required = false) @Valid PayoutReviewDTO request,
                                                     Principal principal) {
        return ApiResult.ok(payoutService.approve(payoutNo, operator(principal),
                request == null ? null : request.remark()));
    }

    /**
     * 复核退回：PENDING_APPROVAL → REJECTED，未记账，发起人改完可重新提交。
     *
     * @param payoutNo  打款单号
     * @param request   退回原因
     * @param principal 复核人
     * @return 打款单
     */
    @PostMapping("/payout-orders/{payoutNo}/reject")
    @PreAuthorize("hasAuthority('settlement:return')")
    public ApiResult<SettlementPayout> rejectPayout(@PathVariable String payoutNo,
                                                    @RequestBody(required = false) @Valid PayoutReviewDTO request,
                                                    Principal principal) {
        return ApiResult.ok(payoutService.reject(payoutNo, operator(principal),
                request == null ? null : request.remark()));
    }

    /**
     * 审批轨迹：提交、复核通过、退回的完整留痕。
     *
     * @param payoutNo 打款单号
     * @return 审批记录
     */
    @GetMapping("/payout-orders/{payoutNo}/approvals")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<PayoutApproval>> payoutApprovals(@PathVariable String payoutNo) {
        return ApiResult.ok(payoutService.approvals(payoutNo));
    }

    /**
     * 银行回执成功：扣减锁定金额，出款完成。
     *
     * @param payoutNo 打款单号
     * @return 打款单
     */
    @PostMapping("/payout-orders/{payoutNo}/complete")
    @PreAuthorize("hasAuthority('settlement:payout')")
    public ApiResult<SettlementPayout> completePayout(@PathVariable String payoutNo) {
        return ApiResult.ok(payoutService.complete(payoutNo));
    }

    /**
     * 银行回执失败：锁定金额释放回可用余额。
     *
     * @param payoutNo 打款单号
     * @param request  失败原因
     * @return 打款单
     */
    @PostMapping("/payout-orders/{payoutNo}/fail")
    @PreAuthorize("hasAuthority('settlement:payout')")
    public ApiResult<SettlementPayout> failPayout(@PathVariable String payoutNo,
                                                  @RequestParam(required = false) String reason) {
        return ApiResult.ok(payoutService.reverse(payoutNo, Enums.PayoutStatus.FAILED, reason));
    }

    /**
     * 银行退票：已出款被打回，本金退回商户可用余额。
     *
     * @param payoutNo 打款单号
     * @param request  退票原因
     * @return 打款单
     */
    @PostMapping("/payout-orders/{payoutNo}/return")
    @PreAuthorize("hasAuthority('settlement:return')")
    public ApiResult<SettlementPayout> returnPayout(@PathVariable String payoutNo,
                                                    @RequestParam(required = false) String reason) {
        return ApiResult.ok(payoutService.reverse(payoutNo, Enums.PayoutStatus.RETURNED, reason));
    }

    /** 结算文件：带 BOM，Excel 直接打开不乱码 */
    @GetMapping("/payout-orders/{payoutNo}/file")
    @PreAuthorize("hasAuthority('settlement:view')")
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

    /**
     * 自动打款计划列表。
     *
     * @return 计划列表
     */
    @GetMapping("/schedules")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<PayoutSchedule>> schedules() {
        return ApiResult.ok(payoutService.schedules());
    }

    /**
     * 新增或修改自动打款计划：到点按计划把可用余额打给商户。
     *
     * @param scheduleNo 计划号，空则新建
     * @param request    计划参数
     * @return 计划
     */
    @PostMapping("/schedules")
    @PreAuthorize("hasAuthority('settlement:run')")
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

    /**
     * 启用 / 停用自动打款计划。
     *
     * @param scheduleNo 计划号
     * @return 计划
     */
    @PostMapping("/schedules/{scheduleNo}/toggle")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<PayoutSchedule> toggleSchedule(@PathVariable String scheduleNo) {
        return ApiResult.ok(payoutService.toggleSchedule(scheduleNo));
    }

    /** 审批留痕落的是登录名，取不到就记 system，避免空操作人 */
    private static String operator(Principal principal) {
        return principal == null || principal.getName() == null ? "system" : principal.getName();
    }
}