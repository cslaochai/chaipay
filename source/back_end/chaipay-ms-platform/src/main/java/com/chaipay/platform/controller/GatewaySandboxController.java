package com.chaipay.platform.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.repository.MerchantRepository;
import com.chaipay.open.gateway.ChaipayClient;
import com.chaipay.open.gateway.ChaipayProperties;
import com.chaipay.platform.dto.SandboxOrderDTO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 开放平台调试台：从「商户侧」代签一笔跨境单，跑通「签名 → 下单 → 支付单」第一段。
 *
 * <p>它不是绕过协议的后门：内部用的就是 ChaipayClient（真实商户接入用的那个 SDK），
 * 签名、验签、协议字段一个不少，差别只是密钥来自演示配置而不是真实商户。
 * 造完单直接拿返回的 trade_no 去「交易链路」页看后面几段。
 */
@RestController
@RequestMapping("/api/dev/sandbox")
public class GatewaySandboxController {

    private static final DateTimeFormatter NO_TS = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private final ChaipayClient client;
    private final ChaipayProperties props;
    private final MerchantRepository merchants;

    public GatewaySandboxController(ChaipayClient client, ChaipayProperties props, MerchantRepository merchants) {
        this.client = client;
        this.props = props;
        this.merchants = merchants;
    }

    /**
     * 调试台的候选项：可用的商户、币种、卡 BIN 样例与网关地址。
     */
    @GetMapping("/options")
    @PreAuthorize("hasAuthority('chaipay:operate')")
    public ApiResult<Map<String, Object>> options() {
        List<Map<String, String>> merchantList = merchants.findTopByStatus(Enums.MerchantStatus.ACTIVE, 20).stream()
                .map(m -> {
                    Map<String, String> row = new LinkedHashMap<>();
                    row.put("merchantNo", m.getMerchantNo());
                    row.put("name", m.getName());
                    row.put("country", m.getCountry());
                    row.put("settlementCurrency", m.getSettlementCurrency());
                    return row;
                })
                .toList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("appId", props.getAppId());
        data.put("gatewayUrl", props.getGatewayUrl() + "/trade/crossborder/precreate");
        data.put("enabled", props.isEnabled());
        data.put("merchants", merchantList);
        data.put("currencies", List.of("USD", "EUR", "GBP", "HKD", "SGD", "JPY", "AED", "THB", "MYR",
                "IDR", "AUD", "CAD", "KRW", "VND", "PHP", "INR", "BRL", "MXN", "TRY", "ZAR", "SAR", "CNY"));
        data.put("methods", List.of("CARD", "WALLET", "BANK_TRANSFER"));
        data.put("strategies", List.of("BALANCED", "COST_FIRST", "SUCCESS_RATE_FIRST", "PRIORITY_FIRST"));
        // 卡 BIN 直接决定风控档位与路由偏好，留几个可复现的样例
        data.put("cardBins", List.of("424242", "555555", "622202", "453201", "622848"));
        return ApiResult.ok(data);
    }

    /**
     * 代签一笔跨境下单请求，返回网关原始响应（含平台签名，客户端已验）。
     *
     * @param req 下单参数
     * @return 网关响应 + 验签结论
     */
    @PostMapping("/crossborder")
    @PreAuthorize("hasAuthority('chaipay:operate')")
    public ApiResult<Map<String, String>> crossBorder(@RequestBody SandboxOrderDTO req) {
        String outTradeNo = req.outTradeNo() == null || req.outTradeNo().isBlank()
                ? "SBX" + LocalDateTime.now().format(NO_TS)
                : req.outTradeNo().trim();
        String currency = req.currency() == null || req.currency().isBlank() ? "USD" : req.currency().toUpperCase();
        String settleCurrency = req.settleCurrency() == null || req.settleCurrency().isBlank()
                ? "CNY" : req.settleCurrency().toUpperCase();

        Map<String, String> resp = client.crossBorderPrecreate(
                outTradeNo,
                req.amount(),
                currency,
                settleCurrency,
                req.country() == null || req.country().isBlank() ? "US" : req.country().toUpperCase(),
                req.cardBin() == null ? "" : req.cardBin(),
                req.paymentMethod() == null || req.paymentMethod().isBlank() ? "CARD" : req.paymentMethod(),
                req.merchantNo(),
                null,
                req.autoCapture() == null || req.autoCapture(),
                req.cardNo(),
                req.expiry(),
                req.channelCode(),
                req.ecom() == null || req.ecom());

        Map<String, String> data = new LinkedHashMap<>(resp);
        // 走到这里说明 ChaipayClient.post 已用平台公钥验过响应签名，否则会抛「响应验签失败」
        data.put("sign_verified", "true");
        return ApiResult.ok(data);
    }
}