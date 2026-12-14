package com.chaipay.dispute.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.dispute.entity.Arbitration;
import com.chaipay.dispute.entity.ChargebackLifecycle;
import com.chaipay.dispute.entity.Representment;
import com.chaipay.dispute.service.DisputeFlowService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 拒付流程接口：调单、正式拒付、举证、仲裁、结案。
 *
 * <p>权限上把「举证」和「仲裁」分开：举证是日常操作，仲裁要花钱，
 * 只给主管，避免一线为了 KPI 硬顶仲裁。
 */
@RestController
@RequestMapping("/api/disputes/flow")
public class DisputeFlowController {

    private final DisputeFlowService service;

    public DisputeFlowController(DisputeFlowService service) {
        this.service = service;
    }

    /**
     * 流程阶段。
     *
     * @param disputeNo 拒付单号
     * @return 阶段列表
     */
    @GetMapping("/{disputeNo}/stages")
    @PreAuthorize("hasAuthority('dispute:view')")
    public ApiResult<List<ChargebackLifecycle>> stages(@PathVariable String disputeNo) {
        return ApiResult.ok(service.stages(disputeNo));
    }

    /**
     * 开案，进入调单阶段。
     *
     * @param disputeNo 拒付单号
     * @param note      备注
     * @return 当前阶段
     */
    @PostMapping("/{disputeNo}/open")
    @PreAuthorize("hasAuthority('dispute:handle')")
    public ApiResult<ChargebackLifecycle> open(@PathVariable String disputeNo,
                                               @RequestParam(required = false) String note) {
        return ApiResult.ok(service.open(disputeNo, note));
    }

    /**
     * 转入正式拒付。
     *
     * @param disputeNo 拒付单号
     * @param note      备注
     * @return 新阶段
     */
    @PostMapping("/{disputeNo}/chargeback")
    @PreAuthorize("hasAuthority('dispute:handle')")
    public ApiResult<ChargebackLifecycle> chargeback(@PathVariable String disputeNo,
                                                     @RequestParam(required = false) String note) {
        return ApiResult.ok(service.escalateToChargeback(disputeNo, note));
    }

    /**
     * 提交举证（再请款）。
     *
     * @param disputeNo 拒付单号
     * @param amountMinor 再请款金额（分），可空
     * @param evidence  举证摘要
     * @return 再请款记录
     */
    @PostMapping("/{disputeNo}/represent")
    @PreAuthorize("hasAuthority('dispute:handle')")
    public ApiResult<Representment> represent(@PathVariable String disputeNo,
                                              @RequestParam(required = false) Long amountMinor,
                                              @RequestParam String evidence) {
        return ApiResult.ok(service.submitRepresentment(disputeNo, amountMinor, evidence));
    }

    /**
     * 再请款历史。
     *
     * @param disputeNo 拒付单号
     * @return 记录
     */
    @GetMapping("/{disputeNo}/representments")
    @PreAuthorize("hasAuthority('dispute:view')")
    public ApiResult<List<Representment>> representments(@PathVariable String disputeNo) {
        return ApiResult.ok(service.representmentHistory(disputeNo));
    }

    /**
     * 申请仲裁。
     *
     * @param disputeNo 拒付单号
     * @param scheme    卡组织，空取 VISA
     * @return 仲裁记录
     */
    @PostMapping("/{disputeNo}/arbitrate")
    @PreAuthorize("hasAuthority('dispute:arbitrate')")
    public ApiResult<Arbitration> arbitrate(@PathVariable String disputeNo,
                                            @RequestParam(required = false) String scheme) {
        return ApiResult.ok(service.fileArbitration(disputeNo, scheme));
    }

    /**
     * 记录仲裁裁决。
     *
     * @param arbitrationNo 仲裁号
     * @param result        WON / LOST / SPLIT
     * @param note          备注
     * @return 仲裁记录
     */
    @PostMapping("/arbitrations/{arbitrationNo}/decide")
    @PreAuthorize("hasAuthority('dispute:arbitrate')")
    public ApiResult<Arbitration> decide(@PathVariable String arbitrationNo,
                                         @RequestParam String result,
                                         @RequestParam(required = false) String note) {
        return ApiResult.ok(service.decide(arbitrationNo, result, note));
    }

    /**
     * 仲裁记录。
     *
     * @param disputeNo 拒付单号
     * @return 记录
     */
    @GetMapping("/{disputeNo}/arbitrations")
    @PreAuthorize("hasAuthority('dispute:view')")
    public ApiResult<List<Arbitration>> arbitrations(@PathVariable String disputeNo) {
        return ApiResult.ok(service.arbitrationHistory(disputeNo));
    }

    /**
     * 逾期阶段扫描（手工触发，定时任务同样调用）。
     *
     * @return 处理条数
     */
    @PostMapping("/expire-overdue")
    @PreAuthorize("hasAuthority('dispute:handle')")
    public ApiResult<Map<String, Object>> expireOverdue() {
        return ApiResult.ok(Map.of("expired", service.expireOverdue()));
    }
}