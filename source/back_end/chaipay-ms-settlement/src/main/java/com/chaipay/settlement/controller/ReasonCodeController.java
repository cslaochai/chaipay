package com.chaipay.settlement.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.settlement.entity.ReasonCode;
import com.chaipay.settlement.service.ReasonCodeService;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 差错码字典接口：查字典、翻译渠道码。 */
@Validated
@RestController
@RequestMapping("/api/reason-codes")
public class ReasonCodeController {

    private final ReasonCodeService service;

    public ReasonCodeController(ReasonCodeService service) {
        this.service = service;
    }

    /**
     * 字典列表，可按码域过滤。
     *
     * @param scope AUTH / PAYOUT / CHARGEBACK / CHANNEL，可空
     * @return 字典行
     */
    @GetMapping
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<List<ReasonCode>> list(@RequestParam(required = false) String scope) {
        return ApiResult.ok(service.list(scope));
    }

    /**
     * 翻译一条来源码。
     *
     * @param source     来源系统，如 CHAIBANK
     * @param sourceCode 原始码，如 R01
     * @return 平台码与处置建议
     */
    @GetMapping("/translate")
    @PreAuthorize("hasAuthority('settlement:view')")
    public ApiResult<ReasonCodeService.Translation> translate(
            @RequestParam @NotBlank(message = "来源系统不能为空") String source,
            @RequestParam @NotBlank(message = "原始码不能为空") String sourceCode) {
        return ApiResult.ok(service.translate(source, sourceCode));
    }
}