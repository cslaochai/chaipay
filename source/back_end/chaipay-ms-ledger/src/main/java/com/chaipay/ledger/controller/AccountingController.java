package com.chaipay.ledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.base.ApiResult;
import com.chaipay.ledger.dto.AdjustmentDTO;
import com.chaipay.ledger.entity.Adjustment;
import com.chaipay.ledger.entity.Voucher;
import com.chaipay.ledger.entity.VoucherLine;
import com.chaipay.ledger.service.AccountingService;
import com.chaipay.ledger.vo.AccountBalanceVO;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 会计接口：凭证、科目余额、调账申请与审批。
 */
@RestController
@RequestMapping("/api/accounting")
public class AccountingController {

    private final AccountingService service;

    public AccountingController(AccountingService service) {
        this.service = service;
    }

    /**
     * 凭证分页。
     *
     * @param periodCode 会计期间，如 2026-12
     * @param bizType    业务类型
     * @param refNo      来源单号
     * @param page       页码
     * @param size       每页条数
     * @return 分页结果
     */
    @GetMapping("/vouchers")
    @PreAuthorize("hasAuthority('accounting:view')")
    public ApiResult<Page<Voucher>> vouchers(@RequestParam(required = false) String periodCode,
                                             @RequestParam(required = false) String bizType,
                                             @RequestParam(required = false) String refNo,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(service.pageVouchers(periodCode, bizType, refNo, page, size));
    }

    /**
     * 凭证分录。
     *
     * @param voucherNo 凭证号
     * @return 分录行
     */
    @GetMapping("/vouchers/{voucherNo}/lines")
    @PreAuthorize("hasAuthority('accounting:view')")
    public ApiResult<List<VoucherLine>> lines(@PathVariable String voucherNo) {
        return ApiResult.ok(service.linesOf(voucherNo));
    }

    /**
     * 按日期补凭证。
     *
     * @param date 业务日期，空取当天
     * @return 生成张数
     */
    @PostMapping("/vouchers/issue")
    @PreAuthorize("hasAuthority('accounting:post')")
    public ApiResult<Map<String, Object>> issue(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate day = date == null ? LocalDate.now() : date;
        return ApiResult.ok(Map.of("date", day.toString(), "created", service.issueForDate(day)));
    }

    /**
     * 科目余额表。
     *
     * @param currency 币种，可空
     * @return 余额行
     */
    @GetMapping("/balances")
    @PreAuthorize("hasAuthority('accounting:view')")
    public ApiResult<List<AccountBalanceVO>> balances(@RequestParam(required = false) String currency) {
        return ApiResult.ok(service.accountBalances(currency));
    }

    /**
     * 调账申请。
     *
     * @param dto 申请入参
     * @return 调账单
     */
    @PostMapping("/adjustments")
    @PreAuthorize("hasAuthority('accounting:adjust')")
    public ApiResult<Adjustment> create(@RequestBody AdjustmentDTO dto) {
        return ApiResult.ok(service.create(dto));
    }

    /**
     * 调账审批：通过即记账出凭证。
     *
     * @param adjustNo 调账单号
     * @param approve  是否通过
     * @param remark   审批意见，可空
     * @return 调账单
     */
    @PostMapping("/adjustments/{adjustNo}/audit")
    @PreAuthorize("hasAuthority('accounting:approve')")
    public ApiResult<Adjustment> audit(@PathVariable String adjustNo,
                                       @RequestParam boolean approve,
                                       @RequestParam(required = false) String remark) {
        return ApiResult.ok(service.audit(adjustNo, approve, remark));
    }

    /**
     * 调账单分页。
     *
     * @param status 状态，可空
     * @param page   页码
     * @param size   每页条数
     * @return 分页结果
     */
    @GetMapping("/adjustments")
    @PreAuthorize("hasAuthority('accounting:view')")
    public ApiResult<Page<Adjustment>> adjustments(@RequestParam(required = false) String status,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(service.pageAdjustments(status, page, size));
    }
}