package com.chaipay.payment.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 下单请求。amountMinor 是交易币种的最小单位，整数，永远不用浮点。
 */
public record CreatePaymentDTO(
        @NotBlank(message = "请输入商户号") String merchantNo,
        @NotBlank(message = "请输入订单号") String orderNo,
        @Min(value = 1, message = "支付金额必须大于 0") long amountMinor,
        @NotBlank(message = "请选择币种")
        @Pattern(regexp = "^[A-Z]{3}$", message = "币种需为 3 位大写字母代码") String currency,
        @Pattern(regexp = "^$|^[A-Z]{3}$", message = "结算币种需为 3 位大写字母代码") String settleCurrency,
        /** 已锁定的报价单号，跨境交易可传；不传则系统按当前中间价自动锁汇 */
        String fxQuoteNo,
        /** 交易发生国家，ISO-3166 alpha-2，空则取商户注册地 */
        String country,
        /** 支付方式，如 CARD / WALLET，空则按 CARD 处理 */
        String paymentMethod,
        /** 卡 BIN，卡交易可传，用于风控与路由 */
        String cardBin,
        /** 指定通道编码，收银台锁定通道时传；不传则按策略自动路由 */
        String channelCode,
        /** 卡号，仅卡交易且需要真实发卡行授权时传；只在本单内存中使用，不落库 */
        @Pattern(regexp = "^$|^\\d{13,19}$", message = "卡号需为 13~19 位数字") String cardNo,
        /** 有效期 MMYY */
        @Pattern(regexp = "^$|^\\d{4}$", message = "有效期格式为 MMYY") String expiry,
        /** 是否电商（无卡）交易，决定发卡行是否强制 3DS */
        boolean ecom,
        @Pattern(regexp = "^$|BALANCED|COST_FIRST|SUCCESS_RATE_FIRST|PRIORITY_FIRST",
        message = "路由策略只能是 BALANCED / COST_FIRST / SUCCESS_RATE_FIRST / PRIORITY_FIRST")
        String strategy,
        /** 授权成功后是否自动请款 */
        boolean autoCapture,
        /** 首次失败后是否允许在本次请求内换通道自动重试 */
        boolean autoRetry) {
}
