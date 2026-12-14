package com.chaipay.settlement.split.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.settlement.split.dto.SplitRuleDTO;
import com.chaipay.settlement.split.entity.SplitReceiver;
import com.chaipay.settlement.split.entity.SplitRecord;
import com.chaipay.settlement.split.entity.SplitRule;
import com.chaipay.settlement.split.entity.SplitSettlement;
import com.chaipay.settlement.split.service.SplitService;
import lombok.RequiredArgsConstructor;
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

/**
 * 分账接口：规则、接收方、执行分账、明细查询。
 *
 * <p>执行是幂等的，同一笔支付重复调用返回首次结果。
 */
@RestController
@RequestMapping("/api/splits")
@RequiredArgsConstructor
public class SplitController {

    private final SplitService service;

    /** 建规则。 */
    @PostMapping("/rules")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<SplitRule> createRule(@RequestBody SplitRuleDTO dto) {
        return ApiResult.ok(service.createRule(dto));
    }

    /** 规则列表。 */
    @GetMapping("/rules")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SplitRule>> rules(@RequestParam(defaultValue = "50") int limit) {
        return ApiResult.ok(service.listRules(limit));
    }

    /** 规则下的接收方。 */
    @GetMapping("/rules/{ruleNo}/receivers")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SplitReceiver>> receivers(@PathVariable String ruleNo) {
        return ApiResult.ok(service.listReceivers(ruleNo));
    }

    /** 关闭规则。 */
    @PostMapping("/rules/{ruleNo}/close")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<SplitRule> close(@PathVariable String ruleNo) {
        return ApiResult.ok(service.closeRule(ruleNo));
    }

    /** 对一笔支付执行分账。 */
    @PostMapping("/execute")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<List<SplitRecord>> execute(@RequestParam String intentNo) {
        return ApiResult.ok(service.execute(intentNo));
    }

    /** 分账明细。 */
    @GetMapping("/records")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SplitRecord>> records(@RequestParam(required = false) String merchantNo,
                                                @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.listRecords(merchantNo, limit));
    }

    /** 生成接收方结算单。 */
    @PostMapping("/settle")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<List<SplitSettlement>> settle(@RequestParam(required = false)
                                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(service.settle(date));
    }

    /** 结算单列表。 */
    @GetMapping("/settlements")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<SplitSettlement>> settlements(@RequestParam(required = false) String status,
                                                        @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(service.listSettlements(status, limit));
    }

    /** 给结算单打款。 */
    @PostMapping("/settlements/{settleNo}/pay")
    @PreAuthorize("hasAuthority('settlement:run')")
    public ApiResult<SplitSettlement> pay(@PathVariable String settleNo) {
        return ApiResult.ok(service.pay(settleNo));
    }
}