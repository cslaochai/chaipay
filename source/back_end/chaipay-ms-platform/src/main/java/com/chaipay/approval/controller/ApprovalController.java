package com.chaipay.approval.controller;

import com.chaipay.approval.dto.ApprovalDecisionDTO;
import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.approval.service.ApprovalService;
import com.chaipay.common.base.ApiResult;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/**
 * 审批工单接口：提交入口留在各业务模块，这里只管审批与查询。
 * 审批资格按工单上的权限码二次校验，审批台开得再大也批不到别的业务。
 */
@RestController
@RequestMapping("/api/approvals/tickets")
public class ApprovalController {

    private final ApprovalService service;

    public ApprovalController(ApprovalService service) {
        this.service = service;
    }

    /**
     * 工单列表：默认全部，可按状态与业务类型过滤。
     *
     * @param status  状态
     * @param bizType 业务类型
     * @return 工单
     */
    @GetMapping
    @PreAuthorize("hasAuthority('approval:view')")
    public ApiResult<List<ApprovalTicket>> list(@RequestParam(required = false) String status,
                                                @RequestParam(required = false) String bizType) {
        return ApiResult.ok(service.list(status, bizType));
    }

    /**
     * 审批工单分页：待审批排最前，total 是库里真实条数。
     *
     * @param status   状态，可空
     * @param bizType  业务类型，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('approval:view')")
    public ApiResult<com.chaipay.common.base.PageResult<ApprovalTicket>> page(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String bizType,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.page(status, bizType, pageNum, pageSize));
    }

    /**
     * 待审批数量，顶栏角标用。
     *
     * @return 数量
     */
    @GetMapping("/waiting-count")
    @PreAuthorize("hasAuthority('approval:view')")
    public ApiResult<Long> waitingCount() {
        return ApiResult.ok(service.waitingCount());
    }

    /**
     * 头部指标：全量待审批与本人待批数量。
     *
     * @param principal 当前登录人
     * @return 指标
     */
    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('approval:view')")
    public ApiResult<java.util.Map<String, Long>> stats(Principal principal) {
        return ApiResult.ok(service.stats(operator(principal)));
    }

    /**
     * 某张业务单据的审批历史。
     *
     * @param bizType 业务类型
     * @param bizNo   业务单号
     * @return 工单
     */
    @GetMapping("/history")
    @PreAuthorize("hasAuthority('approval:view')")
    public ApiResult<List<ApprovalTicket>> history(@RequestParam String bizType,
                                                   @RequestParam String bizNo) {
        return ApiResult.ok(service.history(bizType, bizNo));
    }

    /**
     * 审批通过：执行器落地业务动作，失败整单回滚。
     *
     * @param ticketNo  工单号
     * @param request   审批意见，可空
     * @param principal 审批人
     * @return 工单
     */
    @PostMapping("/{ticketNo}/approve")
    @PreAuthorize("hasAnyAuthority('approval:approve','risk:approve','settlement:approve')")
    public ApiResult<ApprovalTicket> approve(@PathVariable String ticketNo,
                                             @RequestBody(required = false) @Valid ApprovalDecisionDTO request,
                                             Principal principal) {
        return ApiResult.ok(service.approve(ticketNo, operator(principal),
                request == null ? null : request.remark()));
    }

    /**
     * 审批驳回：只改工单，业务单据原样不动。
     *
     * @param ticketNo  工单号
     * @param request   驳回原因
     * @param principal 审批人
     * @return 工单
     */
    @PostMapping("/{ticketNo}/reject")
    @PreAuthorize("hasAnyAuthority('approval:approve','risk:approve','settlement:approve')")
    public ApiResult<ApprovalTicket> reject(@PathVariable String ticketNo,
                                            @RequestBody @Valid ApprovalDecisionDTO request,
                                            Principal principal) {
        return ApiResult.ok(service.reject(ticketNo, operator(principal), request.remark()));
    }

    /**
     * 申请人撤回。
     *
     * @param ticketNo  工单号
     * @param principal 当前登录人
     * @return 工单
     */
    @PostMapping("/{ticketNo}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<ApprovalTicket> cancel(@PathVariable String ticketNo, Principal principal) {
        return ApiResult.ok(service.cancel(ticketNo, operator(principal)));
    }

    /** 审批留痕落登录名，取不到记 system。 */
    private static String operator(Principal principal) {
        return principal == null || principal.getName() == null ? "system" : principal.getName();
    }
}
