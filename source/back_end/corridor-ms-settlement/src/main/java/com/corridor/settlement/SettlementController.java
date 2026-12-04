package com.corridor.settlement;

import com.corridor.common.ApiResult;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/settlements")
public class SettlementController {

    private final SettlementService service;

    public SettlementController(SettlementService service) {
        this.service = service;
    }

    /** 跑清算批：默认 T+1，即结算日 = 今天 */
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

    @PostMapping("/payout")
    public ApiResult<SettlementService.PayoutResult> payout(@RequestParam String merchantNo,
                                                            @RequestParam String currency) {
        return ApiResult.ok(service.payout(merchantNo, currency));
    }
}
