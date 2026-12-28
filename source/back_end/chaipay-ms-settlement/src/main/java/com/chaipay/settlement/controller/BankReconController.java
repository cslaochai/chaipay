package com.chaipay.settlement.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.settlement.entity.BankReconDiff;
import com.chaipay.settlement.entity.BankReconFile;
import com.chaipay.settlement.entity.BankReconLine;
import com.chaipay.settlement.service.BankReconService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 银行对账接口：拉文件、看明细、看差异、处置差异。
 *
 * <p>拉取是写操作（会落库、覆盖旧解析），所以挂 settlement:run；
 * 明细与差异是只读，挂 settlement:view。
 */
@RestController
@RequestMapping("/api/bank-recon")
public class BankReconController {

    private final BankReconService service;

    public BankReconController(BankReconService service) {
        this.service = service;
    }

    /**
     * 拉取某日对账文件并自动勾对，可只重跑单个法人；重跑保留已人工核销的差异结论。
     *
     * @param date  业务日期，空取当天
     * @param orgNo 指定法人号，空表示全部法人
     * @return 文件登记
     */
    @PostMapping("/fetch")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<List<BankReconFile>> fetch(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String orgNo) {
        return ApiResult.ok(service.fetch(date, orgNo));
    }

    /** 已拉取的文件。 */
    @GetMapping("/files")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<BankReconFile>> files(@RequestParam(defaultValue = "30") int limit) {
        return ApiResult.ok(service.listFiles(limit));
    }

    /** 文件明细。 */
    @GetMapping("/files/{fileNo}/lines")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<BankReconLine>> lines(@PathVariable String fileNo) {
        return ApiResult.ok(service.listLines(fileNo));
    }

    /** 差异：传文件号看单份，不传看全部未处理。 */
    @GetMapping("/diffs")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<BankReconDiff>> diffs(@RequestParam(required = false) String fileNo) {
        return ApiResult.ok(service.listDiffs(fileNo));
    }

    /** 处置差异。 */
    @PostMapping("/diffs/{id}/resolve")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<Void> resolve(@PathVariable Long id, @RequestParam(required = false) String remark) {
        service.resolve(id, remark);
        return ApiResult.ok(null);
    }
}