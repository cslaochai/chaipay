package com.chaipay.settlement.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.settlement.dto.ReconResolveDTO;
import com.chaipay.settlement.entity.ReconRecord;
import com.chaipay.settlement.service.ReconService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/recon")
/**
 * 对账接口：跑对账批、查对账记录、处理差错单。
 */
public class ReconController {

    private final ReconService service;

    public ReconController(ReconService service) {
        this.service = service;
    }

    /**
     * 跑对账批：拿渠道账单与本地流水逐笔比对。
     *
     * @param date 对账日期，空则默认昨日
     * @return 对账汇总
     */
    @PostMapping("/run")
    @PreAuthorize("hasAuthority('recon:run')")
    public ApiResult<ReconService.Summary> run(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(service.run(date == null ? LocalDate.now() : date));
    }

    /**
     * 对账记录列表。
     *
     * @param status 状态，可空
     * @param limit  返回条数
     * @return 对账记录
     */
    @GetMapping
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<List<ReconRecord>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(service.list(date));
    }

    /**
     * 对账记录分页：日常列表走这里，total 是全量条数。
     *
     * @param date     对账日，可空
     * @param status   结果，可空
     * @param keyword  对账号/渠道流水号/支付单号，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<com.chaipay.common.base.PageResult<ReconRecord>> page(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.page(date, status, keyword, pageNum, pageSize));
    }

    /**
     * 差错单分页：未处理且非一致的对账记录。
     *
     * @param keyword  交易单号/对账号，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/exceptions/page")
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<com.chaipay.common.base.PageResult<ReconRecord>> exceptionPage(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.pageExceptions(keyword, pageNum, pageSize));
    }

    /**
     * 差错单列表：本地有渠道无、渠道有本地无、金额不一致这几类。
     *
     * @return 差错记录
     */
    @GetMapping("/exceptions")
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<List<ReconRecord>> exceptions() {
        return ApiResult.ok(service.exceptions());
    }

    /**
     * 处理差错：登记处理意见并把记录置为已解决。
     *
     * @param reconId 对账记录号
     * @param request 处理结果
     * @return 对账记录
     */
    @PostMapping("/{reconId}/resolve")
    @PreAuthorize("hasAuthority('recon:resolve')")
    public ApiResult<ReconRecord> resolve(@PathVariable String reconId, @Valid @RequestBody(required = false) ReconResolveDTO request) {
        return ApiResult.ok(service.resolve(reconId, request == null ? null : request.remark()));
    }
}