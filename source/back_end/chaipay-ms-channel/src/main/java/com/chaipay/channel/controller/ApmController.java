package com.chaipay.channel.controller;

import com.chaipay.channel.entity.ApmMethod;
import com.chaipay.channel.entity.ApmProvider;
import com.chaipay.channel.entity.PixCharge;
import com.chaipay.channel.entity.SepaMandate;
import com.chaipay.channel.service.ApmService;
import com.chaipay.common.base.ApiResult;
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
 * 本地支付方式接口：提供方、方式、PIX 收款、SEPA 授权。
 */
@RestController
@RequestMapping("/api/apm")
public class ApmController {

    private final ApmService service;

    public ApmController(ApmService service) {
        this.service = service;
    }

    /**
     * 提供方列表。
     *
     * @return 提供方
     */
    @GetMapping("/providers")
    @PreAuthorize("hasAuthority('apm:view')")
    public ApiResult<List<ApmProvider>> providers() {
        return ApiResult.ok(service.listProviders());
    }

    /**
     * 新建或更新提供方。
     *
     * @param provider 提供方
     * @return 提供方
     */
    @PostMapping("/providers")
    @PreAuthorize("hasAuthority('apm:operate')")
    public ApiResult<ApmProvider> saveProvider(@RequestBody ApmProvider provider) {
        return ApiResult.ok(service.saveProvider(provider));
    }

    /**
     * 方式列表。
     *
     * @param currency 币种，可空
     * @return 方式
     */
    @GetMapping("/methods")
    @PreAuthorize("hasAuthority('apm:view')")
    public ApiResult<List<ApmMethod>> methods(@RequestParam(required = false) String currency) {
        return ApiResult.ok(service.listMethods(currency));
    }

    /**
     * 新建或更新方式。
     *
     * @param method 方式
     * @return 方式
     */
    @PostMapping("/methods")
    @PreAuthorize("hasAuthority('apm:operate')")
    public ApiResult<ApmMethod> saveMethod(@RequestBody ApmMethod method) {
        return ApiResult.ok(service.saveMethod(method));
    }

    /**
     * PIX 收款单列表。
     *
     * @param limit 返回条数
     * @return 收款单
     */
    @GetMapping("/pix/charges")
    @PreAuthorize("hasAuthority('apm:view')")
    public ApiResult<List<PixCharge>> charges(@RequestParam(defaultValue = "50") int limit) {
        return ApiResult.ok(service.recentCharges(limit));
    }

    /**
     * 发起 PIX 收款。
     *
     * @param amountMinor 金额（分）
     * @param attemptNo   支付尝试号，可空
     * @return 收款单（含 EMV 串）
     */
    @PostMapping("/pix/charges")
    @PreAuthorize("hasAuthority('apm:operate')")
    public ApiResult<PixCharge> createPixCharge(@RequestParam long amountMinor,
                                                @RequestParam(required = false) String attemptNo) {
        return ApiResult.ok(service.createPixCharge(amountMinor, attemptNo));
    }

    /**
     * 模拟买家付款。
     *
     * @param chargeNo 收款单号
     * @return 收款单
     */
    @PostMapping("/pix/charges/{chargeNo}/pay")
    @PreAuthorize("hasAuthority('apm:operate')")
    public ApiResult<PixCharge> payPix(@PathVariable String chargeNo) {
        return ApiResult.ok(service.payPix(chargeNo));
    }

    /**
     * PIX 退款。
     *
     * @param chargeNo 收款单号
     * @return 收款单
     */
    @PostMapping("/pix/charges/{chargeNo}/refund")
    @PreAuthorize("hasAuthority('apm:operate')")
    public ApiResult<PixCharge> refundPix(@PathVariable String chargeNo) {
        return ApiResult.ok(service.refundPix(chargeNo));
    }

    /**
     * SEPA 授权列表。
     *
     * @param merchantNo 商户号，可空
     * @return 授权
     */
    @GetMapping("/mandates")
    @PreAuthorize("hasAuthority('apm:view')")
    public ApiResult<List<SepaMandate>> mandates(@RequestParam(required = false) String merchantNo) {
        return ApiResult.ok(service.listMandates(merchantNo));
    }

    /**
     * 登记 SEPA 授权。
     *
     * @param merchantNo 商户号
     * @param iban       付款人 IBAN（服务端脱敏存储）
     * @param umr        债权人标识，可空
     * @param signedAt   签署日期，可空
     * @return 授权
     */
    @PostMapping("/mandates")
    @PreAuthorize("hasAuthority('apm:operate')")
    public ApiResult<SepaMandate> createMandate(
            @RequestParam String merchantNo,
            @RequestParam String iban,
            @RequestParam(required = false) String umr,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate signedAt) {
        return ApiResult.ok(service.createMandate(merchantNo, iban, umr, signedAt));
    }

    /**
     * 撤销授权。
     *
     * @param mandateNo 授权号
     * @return 授权
     */
    @PostMapping("/mandates/{mandateNo}/cancel")
    @PreAuthorize("hasAuthority('apm:operate')")
    public ApiResult<SepaMandate> cancelMandate(@PathVariable String mandateNo) {
        return ApiResult.ok(service.cancelMandate(mandateNo));
    }
}