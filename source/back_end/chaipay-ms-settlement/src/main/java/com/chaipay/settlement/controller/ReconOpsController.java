package com.chaipay.settlement.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.settlement.entity.FileTemplate;
import com.chaipay.settlement.entity.ReconCaseReply;
import com.chaipay.settlement.entity.ReconRule;
import com.chaipay.settlement.entity.ReconTask;
import com.chaipay.settlement.service.ReconOpsService;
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
 * 对账运营接口：规则、任务、差错工单、文件模板。
 */
@RestController
@RequestMapping("/api/recon/ops")
public class ReconOpsController {

    private final ReconOpsService service;

    public ReconOpsController(ReconOpsService service) {
        this.service = service;
    }

    /**
     * 规则列表。
     *
     * @return 规则
     */
    @GetMapping("/rules")
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<List<ReconRule>> rules() {
        return ApiResult.ok(service.listRules());
    }

    /**
     * 新建或更新规则。
     *
     * @param rule 规则
     * @return 规则
     */
    @PostMapping("/rules")
    @PreAuthorize("hasAuthority('recon:rule')")
    public ApiResult<ReconRule> saveRule(@RequestBody ReconRule rule) {
        return ApiResult.ok(service.saveRule(rule));
    }

    /**
     * 启停规则。
     *
     * @param ruleNo 规则号
     * @return 规则
     */
    @PostMapping("/rules/{ruleNo}/toggle")
    @PreAuthorize("hasAuthority('recon:rule')")
    public ApiResult<ReconRule> toggleRule(@PathVariable String ruleNo) {
        return ApiResult.ok(service.toggleRule(ruleNo));
    }

    /**
     * 跑一次对账任务。
     *
     * @param date     对账日期，空取当天
     * @param scope    范围，空取 ALL
     * @param scopeRef 范围取值，空取 *
     * @return 任务终态
     */
    @PostMapping("/tasks")
    @PreAuthorize("hasAuthority('recon:run')")
    public ApiResult<ReconTask> runTask(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String scopeRef) {
        return ApiResult.ok(service.runTask(date, scope, scopeRef));
    }

    /**
     * 任务列表。
     *
     * @param date 日期，空取最近 50 条
     * @return 任务
     */
    @GetMapping("/tasks")
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<List<ReconTask>> tasks(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(service.listTasks(date));
    }

    /**
     * 工单回复列表。
     *
     * @param caseNo 工单号
     * @return 回复
     */
    @GetMapping("/cases/{caseNo}/replies")
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<List<ReconCaseReply>> replies(@PathVariable String caseNo) {
        return ApiResult.ok(service.listReplies(caseNo));
    }

    /**
     * 追加工单回复。
     *
     * @param caseNo  工单号
     * @param content 回复内容
     * @return 回复
     */
    @PostMapping("/cases/{caseNo}/replies")
    @PreAuthorize("hasAuthority('recon:resolve')")
    public ApiResult<ReconCaseReply> addReply(@PathVariable String caseNo, @RequestParam String content) {
        return ApiResult.ok(service.addReply(caseNo, content));
    }

    /**
     * 差额在容差内则自动核销。
     *
     * @param caseNo 工单号
     * @return closed 是否已关闭，toleranceHint 提示
     */
    @PostMapping("/cases/{caseNo}/auto-close")
    @PreAuthorize("hasAuthority('recon:resolve')")
    public ApiResult<Map<String, Object>> autoClose(@PathVariable String caseNo) {
        boolean closed = service.autoCloseIfWithinTolerance(caseNo);
        return ApiResult.ok(Map.of("closed", closed,
                "message", closed ? "差额在容差内，已自动核销" : "差额超出容差，需人工处理"));
    }

    /**
     * 文件模板列表。
     *
     * @return 模板
     */
    @GetMapping("/templates")
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<List<FileTemplate>> templates() {
        return ApiResult.ok(service.listTemplates());
    }

    /**
     * 新建或更新模板。
     *
     * @param template 模板
     * @return 模板
     */
    @PostMapping("/templates")
    @PreAuthorize("hasAuthority('recon:rule')")
    public ApiResult<FileTemplate> saveTemplate(@RequestBody FileTemplate template) {
        return ApiResult.ok(service.saveTemplate(template));
    }
}