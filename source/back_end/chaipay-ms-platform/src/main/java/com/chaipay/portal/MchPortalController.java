package com.chaipay.portal;

import com.chaipay.common.base.ApiResult;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.vo.PaymentDetailVO;
import com.chaipay.settlement.service.SettlementService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * 商户自助控制台接口。
 *
 * <p>与运营台的差别只有一条：这里不接收 merchantNo，商户号取自登录态。
 * 其余口径（金额、状态、结算单）直接复用运营台的服务，避免商户看到的总和平台账上不一样。
 *
 * <p>权限点用 mch:**，与运营台的 payment:* / refund:* 完全隔离：
 * 平台岗即使有交易权限，也进不来；商户即使有 mch:trade:view，也调不到运营台接口。
 */
@Validated
@RestController
@RequestMapping("/api/mch")
public class MchPortalController {

    private final MchPortalService portal;

    public MchPortalController(MchPortalService portal) {
        this.portal = portal;
    }

    /**
     * 商户档案：主体、结算币种、费率、账户。
     */
    @GetMapping("/profile")
    @PreAuthorize("hasAuthority('mch:dashboard:view')")
    public ApiResult<MchPortalService.Profile> profile() {
        return ApiResult.ok(portal.profile(MchContext.merchantNo()));
    }

    /**
     * 商户总览。
     */
    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('mch:dashboard:view')")
    public ApiResult<MchPortalService.Overview> overview() {
        return ApiResult.ok(portal.overview(MchContext.merchantNo()));
    }

    /**
     * 交易列表。
     *
     * @param status  交易状态，可空
     * @param keyword 平台单号或商户订单号，可空
     * @param days    回看天数，默认 30
     * @param limit   返回条数，1~500
     */
    @GetMapping("/payments")
    @PreAuthorize("hasAuthority('mch:trade:view')")
    public ApiResult<List<PaymentIntent>> payments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "30") @Min(value = 1, message = "回看天数至少 1 天")
            @Max(value = 365, message = "回看天数最多 365 天") int days,
            @RequestParam(defaultValue = "100") @Min(value = 1, message = "查询条数至少为 1")
            @Max(value = 500, message = "查询条数最多 500") int limit) {
        return ApiResult.ok(portal.payments(MchContext.merchantNo(), status, keyword, days, limit));
    }

    /**
     * 商户交易分页：窗口内按条件切页，total 是本商户真实笔数。
     *
     * @param status   交易状态，可空
     * @param keyword  平台单号或商户订单号，可空
     * @param days     回看天数，默认 30
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/payments/page")
    @PreAuthorize("hasAuthority('mch:trade:view')")
    public ApiResult<com.chaipay.common.base.PageResult<com.chaipay.payment.entity.PaymentIntent>> paymentsPage(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "30") @Min(value = 1, message = "回看天数至少 1 天")
            @Max(value = 365, message = "回看天数最多 365 天") int days,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(portal.paymentsPage(MchContext.merchantNo(), status, keyword, days, pageNum, pageSize));
    }

    /**
     * 到账播报：本商户最近已收款的交易，商户中心轮询后语音提示「收款到账」。
     *
     * @param days  回看天数，默认 1（今天）
     * @param limit 最多返回条数，1~50
     */
    @GetMapping("/receipts")
    @PreAuthorize("hasAuthority('mch:dashboard:view')")
    public ApiResult<List<MchPortalService.ReceiptView>> receipts(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "回看天数至少 1 天")
            @Max(value = 30, message = "回看天数最多 30 天") int days,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "查询条数至少为 1")
            @Max(value = 50, message = "查询条数最多 50") int limit) {
        return ApiResult.ok(portal.receipts(MchContext.merchantNo(), days, limit));
    }

    /**
     * 交易详情。
     */
    @GetMapping("/payments/{intentNo}")
    @PreAuthorize("hasAuthority('mch:trade:view')")
    public ApiResult<PaymentDetailVO> paymentDetail(@PathVariable String intentNo) {
        return ApiResult.ok(portal.paymentDetail(MchContext.merchantNo(), intentNo));
    }

    /**
     * 退款单列表。
     */
    @GetMapping("/refunds")
    @PreAuthorize("hasAuthority('mch:trade:view')")
    public ApiResult<List<Refund>> refunds(
            @RequestParam(defaultValue = "200") @Min(1) @Max(500) int limit) {
        return ApiResult.ok(portal.refunds(MchContext.merchantNo(), limit));
    }

    /**
     * 结算单：清算批次里属于本商户的那一份。
     */
    @GetMapping("/statements")
    @PreAuthorize("hasAuthority('mch:recon:view')")
    public ApiResult<List<SettlementService.StatementRow>> statements() {
        return ApiResult.ok(portal.statements(MchContext.merchantNo()));
    }

    /**
     * 打款记录。
     */
    @GetMapping("/payouts")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<List<SettlementService.PayoutRow>> payouts() {
        return ApiResult.ok(portal.payouts(MchContext.merchantNo()));
    }

    /**
     * 支付账户。
     */
    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<List<MchPortalService.AccountView>> accounts() {
        return ApiResult.ok(portal.accountViews(MchContext.merchantNo()));
    }

    /**
     * 交易账单下载，按自然月。
     *
     * @param month 账单月份，格式 yyyy-MM
     */
    @GetMapping("/bills")
    @PreAuthorize("hasAuthority('mch:bill:export')")
    public ResponseEntity<byte[]> bill(@RequestParam String month) {
        String merchantNo = MchContext.merchantNo();
        byte[] body = portal.tradeBill(merchantNo, month);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"bill-" + merchantNo + "-" + month + ".csv\"")
                .contentType(new MediaType("text", "csv"))
                .body(body);
    }

    /**
     * 交易明细导出：与交易页同口径，按条件导出 CSV，给财务直接进 Excel。
     *
     * @param days    时间窗口天数
     * @param status  交易状态，空表示全部
     * @param keyword 平台单号 / 商户订单号
     */
    @GetMapping("/reports/payments.csv")
    @PreAuthorize("hasAuthority('mch:bill:export')")
    public ResponseEntity<byte[]> exportPayments(
            @RequestParam(defaultValue = "30") @Min(1) @Max(365) int days,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        String merchantNo = MchContext.merchantNo();
        String csv = portal.paymentsCsv(merchantNo, status, keyword, days);
        // BOM 头：Excel 双击打开不乱码
        byte[] body = ("\ufeff" + csv).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"payments-" + merchantNo + "-" + LocalDate.now() + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    /**
     * 结算设置：周期、自动打款、起结金额。
     */
    @GetMapping("/settlement-settings")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<MchPortalService.SettlementSettings> settlementSettings() {
        return ApiResult.ok(portal.settlementSettings(MchContext.merchantNo()));
    }

    /**
     * 修改结算设置：改完对下一结算周期生效。
     */
    @PostMapping("/settlement-settings")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<MchPortalService.SettlementSettings> updateSettlementSettings(
            @RequestBody MchPortalService.SettlementSettingsCmd cmd) {
        return ApiResult.ok(portal.updateSettlementSettings(MchContext.merchantNo(), cmd));
    }

    /**
     * Webhook 投递记录：排查「钱到了、我的系统没收到通知」的第一现场。
     */
    @GetMapping("/developer/events")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<List<MchPortalService.WebhookEventView>> webhookEvents() {
        return ApiResult.ok(portal.webhookEvents(MchContext.merchantNo()));
    }

    /**
     * 重发一条事件：状态改回待投递，由外盒轮询器重新投一次。
     */
    @PostMapping("/developer/events/{eventId}/resend")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<Void> resendEvent(@PathVariable String eventId) {
        portal.resendEvent(MchContext.merchantNo(), eventId);
        return ApiResult.ok(null);
    }

    /**
     * 结算卡列表（卡号脱敏）。
     */
    @GetMapping("/settle-accounts")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<List<MchPortalService.SettleCardView>> settleCards() {
        return ApiResult.ok(portal.settleCards(MchContext.merchantNo()));
    }

    /**
     * 提交结算卡变更，进平台审核。
     */
    @PostMapping("/settle-accounts")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<MchPortalService.SettleCardView> submitSettleCard(
            @RequestBody MchPortalService.SettleCardCmd request) {
        return ApiResult.ok(portal.submitSettleCard(MchContext.merchantNo(), request));
    }

    /**
     * 子账号列表。
     */
    @GetMapping("/users")
    @PreAuthorize("hasAuthority('mch:user:manage')")
    public ApiResult<List<MchPortalService.MchUserView>> users() {
        return ApiResult.ok(portal.users(MchContext.merchantNo()));
    }

    /**
     * 新增子账号。
     */
    @PostMapping("/users")
    @PreAuthorize("hasAuthority('mch:user:manage')")
    public ApiResult<MchPortalService.MchUserView> createUser(
            @RequestBody MchPortalService.MchUserCmd request) {
        return ApiResult.ok(portal.createUser(MchContext.merchantNo(), request));
    }

    /**
     * 启用/停用子账号。
     */
    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasAuthority('mch:user:manage')")
    public ApiResult<Void> updateUserStatus(@PathVariable Long id, @RequestParam String status) {
        portal.updateUserStatus(MchContext.merchantNo(), id, status);
        return ApiResult.ok(null);
    }

    /**
     * 重置子账号密码。
     */
    @PostMapping("/users/{id}/password")
    @PreAuthorize("hasAuthority('mch:user:manage')")
    public ApiResult<Void> resetUserPassword(@PathVariable Long id, @RequestBody PasswordCmd request) {
        portal.resetUserPassword(MchContext.merchantNo(), id, request.password());
        return ApiResult.ok(null);
    }

    /**
     * 开发者设置：应用号、密钥、回调地址。
     */
    @GetMapping("/developer")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<MchPortalService.DeveloperView> developer() {
        return ApiResult.ok(portal.developer(MchContext.merchantNo()));
    }

    /**
     * 修改回调地址。
     */
    @PostMapping("/developer/webhook")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<MchPortalService.DeveloperView> updateWebhook(@RequestBody WebhookCmd request) {
        return ApiResult.ok(portal.updateWebhook(MchContext.merchantNo(), request.webhookUrl()));
    }

    /**
     * 重置 API 密钥。
     */
    @PostMapping("/developer/secret")
    @PreAuthorize("hasAuthority('mch:account:view')")
    public ApiResult<MchPortalService.DeveloperView> resetSecret() {
        return ApiResult.ok(portal.resetSecret(MchContext.merchantNo()));
    }

    /**
     * 拒付案件列表。
     */
    @GetMapping("/disputes")
    @PreAuthorize("hasAuthority('mch:dispute:view')")
    public ApiResult<List<Dispute>> disputes() {
        return ApiResult.ok(portal.disputes(MchContext.merchantNo()));
    }

    /**
     * 提交拒付举证。
     */
    @PostMapping("/disputes/{disputeNo}/evidence")
    @PreAuthorize("hasAuthority('mch:dispute:evidence')")
    public ApiResult<Dispute> submitEvidence(@PathVariable String disputeNo,
                                             @RequestBody(required = false) EvidenceCmd request) {
        return ApiResult.ok(portal.submitEvidence(MchContext.merchantNo(), disputeNo,
                request == null ? null : request.note()));
    }

    /**
     * 接受拒付，放弃申诉。
     */
    @PostMapping("/disputes/{disputeNo}/accept")
    @PreAuthorize("hasAuthority('mch:dispute:evidence')")
    public ApiResult<Dispute> acceptDispute(@PathVariable String disputeNo) {
        return ApiResult.ok(portal.acceptDispute(MchContext.merchantNo(), disputeNo));
    }

    /** 重置口令入参。 */
    public record PasswordCmd(String password) {
    }

    /** 回调地址入参。 */
    public record WebhookCmd(String webhookUrl) {
    }

    /** 举证说明入参。 */
    public record EvidenceCmd(String note) {
    }
}