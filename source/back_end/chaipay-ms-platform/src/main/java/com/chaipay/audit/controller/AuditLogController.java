package com.chaipay.audit.controller;

import com.chaipay.audit.entity.AuditLog;
import com.chaipay.audit.service.AuditLogService;
import com.chaipay.common.base.ApiResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 操作审计接口：只读，任何人不能改审计行。
 */
@RestController
@RequestMapping("/api/audit/logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /**
     * 审计列表。
     *
     * @param operator 操作人账号，模糊
     * @param module   模块，如 MERCHANT / SETTLEMENT
     * @param result   SUCCESS / FAILED
     * @param keyword  关键字，匹配对象号或摘要
     * @return 审计行
     */
    @GetMapping
    @PreAuthorize("hasAuthority('audit:view')")
    public ApiResult<List<AuditLog>> list(@RequestParam(required = false) String operator,
                                          @RequestParam(required = false) String module,
                                          @RequestParam(required = false) String result,
                                          @RequestParam(required = false) String keyword) {
        return ApiResult.ok(auditLogService.list(operator, module, result, keyword));
    }
}
