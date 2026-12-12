package com.chaipay.payment.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.payment.entity.RiskRule;
import com.chaipay.payment.service.RiskRuleService;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 风控规则接口：规则维护、启停与上线前试算。
 */
@Validated
@RestController
@RequestMapping("/api/risk/rules")
public class RiskRuleController {

    private final RiskRuleService service;

    public RiskRuleController(RiskRuleService service) {
        this.service = service;
    }

    /**
     * 规则列表：每个规则号只显示最新版本。
     *
     * @return 规则列表
     */
    @GetMapping
    @PreAuthorize("hasAuthority('risk:view')")
    public ApiResult<List<RiskRule>> list() {
        return ApiResult.ok(service.list());
    }

    /**
     * 新增或修改规则：修改会生成新版本并停用旧版。
     *
     * @param ruleNo     规则号，空表示新增
     * @param ruleName   规则名称
     * @param ruleGroup  分组
     * @param expression 表达式
     * @param action     命中动作
     * @param priority   优先级
     * @return 生效的规则版本
     */
    @PostMapping
    @PreAuthorize("hasAuthority('risk:rule')")
    public ApiResult<RiskRule> save(@RequestParam(required = false) String ruleNo,
                                    @RequestParam @NotBlank(message = "规则名称不能为空") String ruleName,
                                    @RequestParam(required = false) String ruleGroup,
                                    @RequestParam @NotBlank(message = "表达式不能为空") String expression,
                                    @RequestParam(required = false) String action,
                                    @RequestParam(required = false) Integer priority) {
        return ApiResult.ok(service.save(ruleNo, ruleName, ruleGroup, expression, action, priority));
    }

    /**
     * 启用 / 停用规则。
     *
     * @param ruleNo 规则号
     * @return 更新后的规则
     */
    @PostMapping("/{ruleNo}/toggle")
    @PreAuthorize("hasAuthority('risk:rule')")
    public ApiResult<RiskRule> toggle(@PathVariable String ruleNo) {
        return ApiResult.ok(service.toggle(ruleNo));
    }

    /**
     * 表达式试算：改完先跑一遍再启用。
     *
     * @param expression 表达式
     * @param amount     金额，货币主单位
     * @param country    国家
     * @param cardBin    卡 BIN
     * @param riskLevel  商户风险等级
     * @return 是否命中
     */
    @GetMapping("/test")
    @PreAuthorize("hasAuthority('risk:rule')")
    public ApiResult<Boolean> test(@RequestParam @NotBlank(message = "表达式不能为空") String expression,
                                   @RequestParam(required = false) BigDecimal amount,
                                   @RequestParam(required = false) String country,
                                   @RequestParam(required = false) String cardBin,
                                   @RequestParam(required = false) String riskLevel) {
        return ApiResult.ok(service.test(expression, amount, country, cardBin, riskLevel));
    }
}