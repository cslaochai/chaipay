package com.chaipay.reserve.controller;

import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.approval.service.ApprovalService;
import com.chaipay.common.base.ApiResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.reserve.service.ReserveService;
import com.chaipay.settlement.entity.SettlementRelease;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 结算保证金接口：暂扣、释放、到期批量释放与按批次计提。
 */
@Validated
@RestController
@RequestMapping("/api/settlements/reserves")
public class ReserveController {

    private final ReserveService service;
    private final ApprovalService approvalService;

    public ReserveController(ReserveService service, ApprovalService approvalService) {
        this.service = service;
        this.approvalService = approvalService;
    }

    /**
     * 暂扣列表：可按商户号与状态过滤。
     *
     * @param merchantNo 商户号，可空
     * @param status     HOLDING / RELEASED，可空
     * @return 暂扣行
     */
    @GetMapping
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<ReserveService.HoldRow>> list(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(service.holds(merchantNo, status));
    }

    /**
     * 暂扣分页：服务端切页，total 是库里真实条数。
     *
     * @param merchantNo 商户号，可空
     * @param status     状态，可空
     * @param pageNum    页码
     * @param pageSize   每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<com.chaipay.common.base.PageResult<ReserveService.HoldRow>> page(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.holdsPage(merchantNo, status, pageNum, pageSize));
    }

    /**
     * 释放流水分页。
     *
     * @param holdNo   暂扣号，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/releases/page")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<com.chaipay.common.base.PageResult<com.chaipay.settlement.entity.SettlementRelease>> releasesPage(
            @RequestParam(required = false) String holdNo,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.releasesPage(holdNo, pageNum, pageSize));
    }

    /**
     * 按币种汇总在扣与已释放金额。
     *
     * @return 汇总行
     */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<ReserveService.SummaryRow>> summary() {
        return ApiResult.ok(service.summary());
    }

    /**
     * 释放流水。
     *
     * @param holdNo 暂扣号，可空
     * @return 释放记录
     */
    @GetMapping("/releases")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SettlementRelease>> releases(@RequestParam(required = false) String holdNo) {
        return ApiResult.ok(service.releases(holdNo));
    }

    /**
     * 手工暂扣：风控冻结、拒付冻结、人工留存。
     *
     * @param merchantNo  商户号
     * @param currency    结算币种
     * @param amountMinor 金额（分）
     * @param holdType    类型，默认 MANUAL
     * @param reason      原因
     * @return 暂扣行
     */
    @PostMapping("/accrue")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<ReserveService.HoldRow> accrue(
            @RequestParam @NotBlank(message = "商户号不能为空") String merchantNo,
            @RequestParam @NotBlank(message = "结算币种不能为空")
            @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String currency,
            @RequestParam long amountMinor,
            @RequestParam(required = false) String holdType,
            @RequestParam(required = false) String reason) {
        return ApiResult.ok(service.accrue(merchantNo, currency, amountMinor, holdType, reason));
    }

    /**
     * 按清算批次计提保证金：净额 × 商户留存比例，同批次只计提一次。
     *
     * @param batchNo 结算批次号
     * @return 新增的暂扣行
     */
    @PostMapping("/accrue/batch/{batchNo}")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<List<ReserveService.HoldRow>> accrueForBatch(@PathVariable String batchNo) {
        return ApiResult.ok(service.accrueForBatch(batchNo));
    }

    /**
     * 申请释放一笔暂扣：只生成审批工单，钱不动，等风控审批通过才退回待结算。
     *
     * @param holdNo    暂扣号
     * @param reason    申请原因
     * @param principal 申请人
     * @return 审批工单
     */
    @PostMapping("/{holdNo}/apply-release")
    @PreAuthorize("hasAuthority('settlement:approve')")
    public ApiResult<ApprovalTicket> applyRelease(@PathVariable String holdNo,
                                                  @RequestParam(required = false) String reason,
                                                  Principal principal) {
        String applicant = principal == null || principal.getName() == null ? "system" : principal.getName();
        return ApiResult.ok(approvalService.submit(Enums.ApprovalBizType.RESERVE_RELEASE,
                holdNo, reason, applicant));
    }

    /**
     * 到期批量释放：只放保证金，按商户观察天数判断。
     *
     * @return 本次释放的暂扣行
     */
    @PostMapping("/release-due")
    @PreAuthorize("hasAuthority('settlement:approve')")
    public ApiResult<List<ReserveService.HoldRow>> releaseDue() {
        return ApiResult.ok(service.releaseDue());
    }
}