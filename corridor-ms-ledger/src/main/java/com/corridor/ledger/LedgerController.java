package com.corridor.ledger;

import com.corridor.common.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ledger")
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    /** 试算平衡：每个币种的借方合计必须等于贷方合计，diff 必须为 0 */
    @GetMapping("/trial-balance")
    public ApiResult<List<LedgerService.TrialBalanceRow>> trialBalance() {
        return ApiResult.ok(ledgerService.trialBalance());
    }

    @GetMapping("/accounts")
    public ApiResult<List<AccountView>> accounts() {
        List<AccountView> list = new ArrayList<>();
        for (LedgerAccount a : ledgerService.accounts()) {
            list.add(new AccountView(a.getAccountNo(), a.getName(), a.getType().name(),
                    a.getCurrency(), ledgerService.balanceOf(a.getAccountNo())));
        }
        return ApiResult.ok(list);
    }

    @GetMapping("/entries")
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

    @GetMapping("/health")
    public ApiResult<Map<String, Object>> health() {
        List<LedgerService.TrialBalanceRow> rows = ledgerService.trialBalance();
        boolean allBalanced = rows.stream().allMatch(LedgerService.TrialBalanceRow::balanced);
        return ApiResult.ok(Map.of("balanced", allBalanced, "currencies", rows.size()));
    }

    public record AccountView(String accountNo, String name, String type, String currency, long balanceMinor) {
    }
}
