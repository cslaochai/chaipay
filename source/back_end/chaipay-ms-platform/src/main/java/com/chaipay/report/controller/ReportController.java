package com.chaipay.report.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.report.entity.ReportInstance;
import com.chaipay.report.entity.ReportTemplate;
import com.chaipay.report.service.ReportService;
import jakarta.validation.constraints.NotBlank;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 报表中心接口：模板列表、生成、下载中心与文件下载。
 */
@Validated
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    /**
     * 可用报表模板。
     *
     * @return 模板列表
     */
    @GetMapping("/templates")
    @PreAuthorize("hasAuthority('report:view')")
    public ApiResult<List<ReportTemplate>> templates() {
        return ApiResult.ok(service.templates());
    }

    /**
     * 下载中心：已生成的报表实例。
     *
     * @return 实例列表
     */
    @GetMapping("/instances")
    @PreAuthorize("hasAuthority('report:view')")
    public ApiResult<List<ReportInstance>> instances() {
        return ApiResult.ok(service.instances());
    }

    /**
     * 下载中心分页。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/instances/page")
    @PreAuthorize("hasAuthority('report:view')")
    public ApiResult<com.chaipay.common.base.PageResult<ReportInstance>> instancesPage(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.instancesPage(pageNum, pageSize));
    }

    /**
     * 生成报表：按模板与日期区间出 CSV。
     *
     * @param templateNo 模板号
     * @param from       起始日期，可空
     * @param to         截止日期，可空
     * @return 报表实例
     */
    @PostMapping("/generate")
    @PreAuthorize("hasAuthority('report:export')")
    public ApiResult<ReportInstance> generate(
            @RequestParam @NotBlank(message = "请选择报表模板") String templateNo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResult.ok(service.generate(templateNo, from, to));
    }

    /**
     * 下载生成的 CSV，带 BOM，Excel 直接打开不乱码。
     *
     * @param instanceNo 实例号
     * @return CSV 文件
     */
    @GetMapping("/instances/{instanceNo}/download")
    @PreAuthorize("hasAuthority('report:export')")
    public ResponseEntity<byte[]> download(@PathVariable String instanceNo) {
        byte[] body = service.download(instanceNo);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + service.fileName(instanceNo) + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }
}