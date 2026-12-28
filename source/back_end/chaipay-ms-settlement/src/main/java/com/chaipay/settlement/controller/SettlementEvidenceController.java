package com.chaipay.settlement.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.settlement.entity.BankReturn;
import com.chaipay.settlement.entity.ClearingFile;
import com.chaipay.settlement.entity.SettlementPayout;
import com.chaipay.settlement.entity.SettlementStatement;
import com.chaipay.settlement.service.ClearingFileService;
import com.chaipay.settlement.service.PayoutService;
import com.chaipay.settlement.service.SettlementStatementService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 清算证据接口：清算文件三段追溯、冻结结算单、银行退票凭证与改账户重出。
 *
 * <p>与 {@link SettlementController} 分开，避免往已有大控制器里塞新依赖，降低与 main 的合并冲突面。
 */
@Validated
@RestController
@RequestMapping("/api/settlements/evidence")
public class SettlementEvidenceController {

    private final ClearingFileService clearingFiles;
    private final SettlementStatementService statements;
    private final PayoutService payouts;

    public SettlementEvidenceController(ClearingFileService clearingFiles,
                                        SettlementStatementService statements, PayoutService payouts) {
        this.clearingFiles = clearingFiles;
        this.statements = statements;
        this.payouts = payouts;
    }

    /** 清算文件列表：看三段状态（SENT / DELIVERED / ACKED / REJECTED）。 */
    @GetMapping("/clearing-files")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<ClearingFile>> clearingFiles(@RequestParam(defaultValue = "30") int limit) {
        return ApiResult.ok(clearingFiles.recent(limit));
    }

    /** 按文件号（=清算批次号）追溯单张清算文件。 */
    @GetMapping("/clearing-files/{fileNo}")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<ClearingFile> clearingFile(@PathVariable String fileNo) {
        return ApiResult.ok(clearingFiles.require(fileNo));
    }

    /** 冻结结算单列表。 */
    @GetMapping("/statements")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SettlementStatement>> statements(@RequestParam(defaultValue = "30") int limit) {
        return ApiResult.ok(statements.recent(limit));
    }

    /** 某商户的冻结结算单（历史口径可复核）。 */
    @GetMapping("/statements/merchant/{merchantNo}")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SettlementStatement>> statementsOf(@PathVariable String merchantNo) {
        return ApiResult.ok(statements.ofMerchant(merchantNo));
    }

    /** 复核确认一张结算单。 */
    @PostMapping("/statements/{statementNo}/confirm")
    @PreAuthorize("hasAuthority('settlement:approve')")
    public ApiResult<SettlementStatement> confirm(@PathVariable String statementNo) {
        return ApiResult.ok(statements.confirm(statementNo));
    }

    /** 某出款单的银行退票凭证。 */
    @GetMapping("/payout-orders/{payoutNo}/returns")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<BankReturn>> returns(@PathVariable String payoutNo) {
        return ApiResult.ok(payouts.returnsOf(payoutNo));
    }

    /** 退票后改账户重出：新单仍走起打额、对账门禁与复核，不绕过任何守卫。 */
    @PostMapping("/payout-orders/{payoutNo}/reissue")
    @PreAuthorize("hasAuthority('settlement:return')")
    public ApiResult<SettlementPayout> reissue(@PathVariable String payoutNo,
                                               @RequestParam String newAccountNo) {
        return ApiResult.ok(payouts.reissue(payoutNo, newAccountNo));
    }
}
