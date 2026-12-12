package com.chaipay.ledger.controller;

import com.chaipay.common.base.ApiResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.ledger.entity.LedgerAccount;
import com.chaipay.ledger.entity.LedgerEntry;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.ledger.vo.LedgerAccountVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 账本查询接口：试算平衡、科目与余额、分录明细、健康检查。
 */
@RestController
@RequestMapping("/api/ledger")
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    /** 试算平衡：每个币种的借方合计必须等于贷方合计，diff 必须为 0 */
    @GetMapping("/trial-balance")
    @PreAuthorize("hasAuthority('ledger:view')")
    public ApiResult<List<LedgerService.TrialBalanceRow>> trialBalance() {
        return ApiResult.ok(ledgerService.trialBalance());
    }

    /**
     * 科目表与实时余额，服务端分页。
     *
     * @param page     页码
     * @param size     每页条数
     * @param keyword  科目号或名称，可空
     * @param type     科目类型，可空
     * @param currency 币种，可空
     * @return total 与当前页的科目行
     */
    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('ledger:view')")
    public ApiResult<Map<String, Object>> accounts(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String type,
                                                   @RequestParam(required = false) String currency) {
        Page<LedgerAccount> result = ledgerService.pageAccounts(keyword, type, currency, page, size);
        List<LedgerAccountVO> rows = new ArrayList<>();
        for (LedgerAccount a : result.getRecords()) {
            rows.add(new LedgerAccountVO(a.getAccountNo(), a.getName(), a.getType().name(),
                    a.getCurrency(), ledgerService.balanceOf(a.getAccountNo())));
        }
        return ApiResult.ok(Map.of("total", result.getTotal(), "rows", rows));
    }

    /**
     * 分录明细：可按记账批次号 txnId 或业务单号 refNo 查，两者都为空时返回空列表。
     *
     * @param txnId 记账批次号
     * @param refNo 业务单号，如支付意图号
     * @return 分录列表
     */
    @GetMapping("/entries")
    @PreAuthorize("hasAuthority('ledger:view')")
    public ApiResult<List<LedgerEntry>> entries(@RequestParam(required = false) String txnId,
                                                @RequestParam(required = false) String refNo) {
        if (txnId != null && !txnId.isBlank()) {
            return ApiResult.ok(ledgerService.entriesOfTxn(txnId));
        }
        if (refNo != null && !refNo.isBlank()) {
            return ApiResult.ok(ledgerService.entriesOfRef(refNo));
        }
        return ApiResult.ok(List.of());
    }

    /**
     * 账本健康检查：所有币种是否都平衡，供首页状态条使用。
     *
     * @return balanced 是否全部平衡，currencies 参与校验的币种数
     */
    @GetMapping("/health")
    @PreAuthorize("hasAuthority('ledger:view')")
    public ApiResult<Map<String, Object>> health() {
        List<LedgerService.TrialBalanceRow> rows = ledgerService.trialBalance();
        boolean allBalanced = rows.stream().allMatch(LedgerService.TrialBalanceRow::balanced);
        return ApiResult.ok(Map.of("balanced", allBalanced, "currencies", rows.size()));
    }
}