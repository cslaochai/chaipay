package com.chaipay.fee.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.exception.BizException;
import com.chaipay.fee.dto.FeeQuoteDTO;
import com.chaipay.fee.dto.FeeRuleDTO;
import com.chaipay.fee.entity.FeeBill;
import com.chaipay.fee.entity.FeeDetail;
import com.chaipay.fee.entity.FeeRule;
import com.chaipay.fee.entity.FeeRuleTier;
import com.chaipay.fee.entity.PricingSnapshot;
import com.chaipay.fee.service.FeeService;
import com.chaipay.fee.vo.FeeQuoteVO;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
 * 计费接口：规则维护、试算、定价快照、费用明细、商户账单。
 *
 * <p>试算（quote）与实收（price）走同一套解析逻辑，运营在页面上调阈值时看到的结果
 * 就是交易真实会被扣的钱，不会出现「试算 6 块、实扣 6.4」这种口径分叉。
 */
@RestController
@RequestMapping("/api/fee")
public class FeeController {

    private final FeeService service;
    private final PaymentIntentRepository intents;

    public FeeController(FeeService service, PaymentIntentRepository intents) {
        this.service = service;
        this.intents = intents;
    }

    /**
     * 规则列表。
     *
     * @param feeType 费用类型，可空
     * @return 规则列表
     */
    @GetMapping("/rules")
    @PreAuthorize("hasAuthority('fee:view')")
    public ApiResult<List<FeeRule>> rules(@RequestParam(required = false) String feeType) {
        return ApiResult.ok(service.listRules(feeType));
    }

    /**
     * 规则档位。
     *
     * @param ruleNo 规则号
     * @return 档位列表
     */
    @GetMapping("/rules/{ruleNo}/tiers")
    @PreAuthorize("hasAuthority('fee:view')")
    public ApiResult<List<FeeRuleTier>> tiers(@PathVariable String ruleNo) {
        return ApiResult.ok(service.tiersOf(ruleNo));
    }

    /**
     * 新建或更新规则。
     *
     * @param dto 规则入参
     * @return 规则
     */
    @PostMapping("/rules")
    @PreAuthorize("hasAuthority('fee:rule')")
    public ApiResult<FeeRule> saveRule(@RequestBody FeeRuleDTO dto) {
        return ApiResult.ok(service.saveRule(dto));
    }

    /**
     * 启用/停用规则。
     *
     * @param ruleNo 规则号
     * @return 规则
     */
    @PostMapping("/rules/{ruleNo}/toggle")
    @PreAuthorize("hasAuthority('fee:rule')")
    public ApiResult<FeeRule> toggle(@PathVariable String ruleNo) {
        return ApiResult.ok(service.toggle(ruleNo));
    }

    /**
     * 计费试算。
     *
     * @param dto 试算入参
     * @return 逐项构成
     */
    @PostMapping("/quote")
    @PreAuthorize("hasAuthority('fee:view')")
    public ApiResult<FeeQuoteVO> quote(@RequestBody FeeQuoteDTO dto) {
        return ApiResult.ok(service.quote(dto));
    }

    /**
     * 费用明细分页。
     *
     * @param merchantNo 商户号，可空
     * @param from       起始日，可空
     * @param to         截止日，可空
     * @param feeType    费用类型，可空
     * @param page       页码
     * @param size       每页条数
     * @return 分页结果
     */
    @GetMapping("/details")
    @PreAuthorize("hasAuthority('fee:view')")
    public ApiResult<Page<FeeDetail>> details(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String feeType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(service.pageDetails(merchantNo, from, to, feeType, page, size));
    }

    /**
     * 某笔交易的费用构成。
     *
     * @param intentNo 支付意图号
     * @return 费用明细
     */
    @GetMapping("/details/{intentNo}")
    @PreAuthorize("hasAuthority('fee:view')")
    public ApiResult<List<FeeDetail>> detailsOfIntent(@PathVariable String intentNo) {
        return ApiResult.ok(service.detailsOfIntent(intentNo));
    }

    /**
     * 定价快照列表。
     *
     * @param merchantNo 商户号，可空
     * @return 快照
     */
    @GetMapping("/snapshots")
    @PreAuthorize("hasAuthority('fee:view')")
    public ApiResult<List<PricingSnapshot>> snapshots(@RequestParam(required = false) String merchantNo) {
        return ApiResult.ok(service.recentSnapshots(merchantNo));
    }

    /**
     * 对单笔交易补定价（定时任务之外的手工补偿入口）。
     *
     * @param intentNo 支付意图号
     * @return 定价快照
     */
    @PostMapping("/price/{intentNo}")
    @PreAuthorize("hasAuthority('fee:rule')")
    public ApiResult<PricingSnapshot> price(@PathVariable String intentNo) {
        PaymentIntent intent = intents.findByIntentNo(intentNo)
                .orElseThrow(() -> new BizException("支付单不存在：" + intentNo));
        return ApiResult.ok(service.price(intent));
    }

    /**
     * 生成商户周期账单。
     *
     * @param merchantNo 商户号
     * @param from       周期起
     * @param to         周期止
     * @return 账单
     */
    @PostMapping("/bills")
    @PreAuthorize("hasAuthority('fee:bill')")
    public ApiResult<FeeBill> generateBill(
            @RequestParam String merchantNo,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResult.ok(service.generateBill(merchantNo, from, to));
    }

    /**
     * 账单列表。
     *
     * @param merchantNo 商户号，可空
     * @return 账单
     */
    @GetMapping("/bills")
    @PreAuthorize("hasAuthority('fee:view')")
    public ApiResult<List<FeeBill>> bills(@RequestParam(required = false) String merchantNo) {
        return ApiResult.ok(service.listBills(merchantNo));
    }

    /**
     * 账单分页。
     *
     * @param merchantNo 商户号，可空
     * @param pageNum    页码
     * @param pageSize   每页条数
     * @return 分页结果
     */
    @GetMapping("/bills/page")
    @PreAuthorize("hasAuthority('fee:view')")
    public ApiResult<com.chaipay.common.base.PageResult<FeeBill>> billsPage(
            @RequestParam(required = false) String merchantNo,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.pageBills(merchantNo, pageNum, pageSize));
    }
}