package com.chaipay.merchant.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageParam;
import com.chaipay.common.base.PageResult;
import com.chaipay.merchant.dto.MerchantCreateDTO;
import com.chaipay.merchant.dto.MerchantPageQuery;
import com.chaipay.merchant.dto.RateChangeReviewDTO;
import com.chaipay.merchant.dto.RateChangeSubmitDTO;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.entity.MerchantRateChange;
import com.chaipay.merchant.service.MerchantService;
import com.chaipay.merchant.vo.MerchantOptionVO;
import com.chaipay.merchant.vo.RateChangeVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 商户管理接口：进件、分页列表、详情、状态维护，以及费率变更的提交与审核。
 */
@Validated
@RestController
@RequestMapping("/api/merchants")
public class MerchantController {

    private final MerchantService service;

    public MerchantController(MerchantService service) {
        this.service = service;
    }

    /**
     * 商户进件。
     *
     * @param request 进件参数
     * @return 新建的商户
     */
    @PostMapping
    @PreAuthorize("hasAuthority('merchant:create')")
    public ApiResult<Merchant> onboard(@Valid @RequestBody MerchantCreateDTO request) {
        return ApiResult.ok(service.onboard(new MerchantService.CreateMerchantCommand(
                request.name(), request.country(), request.settlementCurrency(),
                request.mcc(), request.feeRateBps(), request.fixedFeeMinor(), request.riskLevel())));
    }

    /**
     * 商户列表，新进件的排前面。后台页面走 /page，这里只给内部脚本取最近 N 条。
     *
     * @param limit 返回条数，默认 100，最大 500
     * @return 商户列表
     */
    @GetMapping
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<List<Merchant>> list(@RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.list(limit));
    }

    /**
     * 后台分页检索。
     *
     * @param query 关键字、注册地、状态与分页参数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<PageResult<Merchant>> page(@ModelAttribute MerchantPageQuery query) {
        return ApiResult.ok(service.page(query));
    }

    /**
     * 商户下拉选项，远程检索前 20 条。
     *
     * @param keyword 商户号或名称关键字，可空
     * @param limit   条数，默认 20，最多 50
     * @return 选项列表
     */
    @GetMapping("/options")
    public ApiResult<List<MerchantOptionVO>> options(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "20") int limit) {
        return ApiResult.ok(service.options(keyword, limit));
    }

    /**
     * 费率变更列表：可按商户号或状态过滤。
     *
     * @param merchantNo 商户号，可空
     * @param status     状态，可空
     * @param param      分页参数
     * @return 分页结果
     */
    @GetMapping("/rate-changes")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<PageResult<RateChangeVO>> rateChanges(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(required = false) String status,
            @ModelAttribute PageParam param) {
        return ApiResult.ok(service.pageRateChanges(merchantNo, status, param));
    }

    /**
     * 待审核费率变更数量，页面角标用。
     *
     * @return 待审核条数
     */
    @GetMapping("/rate-changes/pending-count")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<Long> pendingRateChangeCount() {
        return ApiResult.ok(service.pendingRateChangeCount());
    }

    /**
     * 商户详情。
     *
     * @param merchantNo 商户号
     * @return 商户信息
     */
    @GetMapping("/{merchantNo}")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<Merchant> detail(@PathVariable String merchantNo) {
        return ApiResult.ok(service.require(merchantNo));
    }

    /**
     * 变更商户状态。
     *
     * @param merchantNo 商户号
     * @param status     目标状态：ACTIVE / SUSPENDED / CLOSED
     * @return 更新后的商户
     */
    @PatchMapping("/{merchantNo}/status")
    @PreAuthorize("hasAuthority('merchant:freeze')")
    public ApiResult<Merchant> updateStatus(@PathVariable String merchantNo,
                                            @RequestParam @NotBlank(message = "请选择商户状态") String status) {
        return ApiResult.ok(service.updateStatus(merchantNo, status));
    }

    /**
     * 维护结算保证金：留存比例（万分比）与观察天数，到期由结算侧自动释放。
     *
     * @param merchantNo 商户号
     * @param rateBps    留存比例，万分比，可空
     * @param holdDays   观察天数，可空
     * @return 更新后的商户
     */
    @PatchMapping("/{merchantNo}/reserve")
    @PreAuthorize("hasAuthority('merchant:edit')")
    public ApiResult<Merchant> updateReserve(@PathVariable String merchantNo,
                                             @RequestParam(required = false) Integer rateBps,
                                             @RequestParam(required = false) Integer holdDays) {
        return ApiResult.ok(service.updateReserve(merchantNo, rateBps, holdDays));
    }

    /**
     * 提交费率变更申请。提交后不立即生效，需审核通过。
     *
     * @param merchantNo 商户号
     * @param request    调整后费率、固定手续费与变更原因
     * @param principal  当前登录人
     * @return 新建的申请
     */
    @PostMapping("/{merchantNo}/rate-changes")
    @PreAuthorize("hasAuthority('merchant:edit')")
    public ApiResult<RateChangeVO> submitRateChange(@PathVariable String merchantNo,
                                                    @Valid @RequestBody RateChangeSubmitDTO request,
                                                    Principal principal) {
        MerchantRateChange change = service.submitRateChange(merchantNo, request.feeRateBps(),
                request.fixedFeeMinor(), request.reason(), operator(principal));
        Merchant merchant = service.require(merchantNo);
        return ApiResult.ok(RateChangeVO.of(change, merchant.getName(), merchant.getSettlementCurrency()));
    }

    /**
     * 某商户的费率变更历史。
     *
     * @param merchantNo 商户号
     * @param param      分页参数
     * @return 分页结果
     */
    @GetMapping("/{merchantNo}/rate-changes")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<PageResult<RateChangeVO>> merchantRateChanges(@PathVariable String merchantNo,
                                                                   @ModelAttribute PageParam param) {
        return ApiResult.ok(service.pageRateChanges(merchantNo, null, param));
    }

    /**
     * 审核通过费率变更，通过后新费率立即生效。
     *
     * @param changeNo  变更单号
     * @param request   审核意见
     * @param principal 当前登录人
     * @return 审核后的申请
     */
    @PostMapping("/rate-changes/{changeNo}/approve")
    @PreAuthorize("hasAuthority('merchant:rate:approve')")
    public ApiResult<RateChangeVO> approveRateChange(@PathVariable String changeNo,
                                                     @Valid @RequestBody(required = false) RateChangeReviewDTO request,
                                                     Principal principal) {
        MerchantRateChange change = service.approveRateChange(changeNo, operator(principal),
                request == null ? null : request.remark());
        Merchant merchant = service.require(change.getMerchantNo());
        return ApiResult.ok(RateChangeVO.of(change, merchant.getName(), merchant.getSettlementCurrency()));
    }

    /**
     * 驳回费率变更，商户费率保持不变。
     *
     * @param changeNo  变更单号
     * @param request   驳回原因
     * @param principal 当前登录人
     * @return 审核后的申请
     */
    @PostMapping("/rate-changes/{changeNo}/reject")
    @PreAuthorize("hasAuthority('merchant:rate:approve')")
    public ApiResult<RateChangeVO> rejectRateChange(@PathVariable String changeNo,
                                                    @Valid @RequestBody(required = false) RateChangeReviewDTO request,
                                                    Principal principal) {
        MerchantRateChange change = service.rejectRateChange(changeNo, operator(principal),
                request == null ? null : request.remark());
        Merchant merchant = service.require(change.getMerchantNo());
        return ApiResult.ok(RateChangeVO.of(change, merchant.getName(), merchant.getSettlementCurrency()));
    }

    private static String operator(Principal principal) {
        return principal == null || principal.getName() == null ? "system" : principal.getName();
    }
}