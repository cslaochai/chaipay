package com.chaipay.open.gateway;

import com.chaipay.common.exception.BizException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 商户侧客户端：把开放平台的协议封在这一层，业务代码只看到「下单/查单/关单/退款/拉账单」。
 *
 * <p>每个请求都用应用私钥签，收到响应先验平台公钥的签 —— 只信任签名，不信任 HTTP 200。
 * 这一层也是面试里最容易被追问的地方：验签失败、响应被改、重放，分别怎么处理。
 */
@Component
public class ChaipayClient {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ChaipayProperties props;
    private final RestClient http = RestClient.create();

    public ChaipayClient(ChaipayProperties props) {
        this.props = props;
    }

    /**
     * 调用网关统一下单，返回渠道侧表单参数。
     */
    public Map<String, String> precreate(String outTradeNo, String totalAmount, String currency,
                                         String subject, String merchantNo, String notifyUrl) {
        Map<String, String> params = base("chaipay.trade.precreate");
        params.put("out_trade_no", outTradeNo);
        params.put("total_amount", totalAmount);
        params.put("currency", currency);
        params.put("subject", subject);
        params.put("merchant_no", merchantNo);
        params.put("notify_url", notifyUrl == null ? props.getNotifyUrl() : notifyUrl);
        return post("/trade/precreate", params);
    }

    /**
     * 调用网关查单。
     */
    public Map<String, String> query(String outTradeNo) {
        Map<String, String> params = base("chaipay.trade.query");
        params.put("out_trade_no", outTradeNo);
        return post("/trade/query", params);
    }

    /**
     * 调用网关关单。
     */
    public Map<String, String> close(String outTradeNo) {
        Map<String, String> params = base("chaipay.trade.close");
        params.put("out_trade_no", outTradeNo);
        return post("/trade/close", params);
    }

    /**
     * 跨境下单：交易币种与结算币种不同，受理时按报价锁汇。
     *
     * <p>与当面付相比只多三个业务字段 —— 结算币种、发生国家、卡 BIN：
     * 它们决定走哪条通道、按什么价换汇、命中哪些风控与合规规则。
     *
     * @param autoCapture 是否受理即请款，跨境长链路一般传 false，等清算前再确认
     */
    public Map<String, String> crossBorderPrecreate(String outTradeNo, String totalAmount, String currency,
                                                    String settleCurrency, String country, String cardBin,
                                                    String paymentMethod, String merchantNo,
                                                    String notifyUrl, boolean autoCapture) {
        Map<String, String> params = base("chaipay.trade.crossborder.precreate");
        params.put("out_trade_no", outTradeNo);
        params.put("total_amount", totalAmount);
        params.put("currency", currency);
        params.put("settle_currency", settleCurrency);
        params.put("country", country);
        params.put("card_bin", cardBin);
        params.put("payment_method", paymentMethod);
        params.put("merchant_no", merchantNo);
        params.put("notify_url", notifyUrl == null ? props.getNotifyUrl() : notifyUrl);
        params.put("auto_capture", autoCapture ? "true" : "false");
        return post("/trade/crossborder/precreate", params);
    }

    /**
     * 带卡要素的跨境下单：收银台把卡号、有效期与锁定通道一起交上来，
     * 平台据此直连发卡行做授权，3DS 挑战结果由收银台回填。
     *
     * @param cardNo      卡号，只在本单内使用，不落库
     * @param expiry      有效期 MMYY
     * @param channelCode 指定通道，如 CHAIBANK_CN；空则按策略路由
     * @param ecom        是否电商（无卡）交易，决定发卡行是否强制 3DS
     */
    public Map<String, String> crossBorderPrecreate(String outTradeNo, String totalAmount, String currency,
                                                    String settleCurrency, String country, String cardBin,
                                                    String paymentMethod, String merchantNo,
                                                    String notifyUrl, boolean autoCapture,
                                                    String cardNo, String expiry, String channelCode, boolean ecom) {
        Map<String, String> params = base("chaipay.trade.crossborder.precreate");
        params.put("out_trade_no", outTradeNo);
        params.put("total_amount", totalAmount);
        params.put("currency", currency);
        params.put("settle_currency", settleCurrency);
        params.put("country", country);
        params.put("card_bin", cardBin);
        params.put("payment_method", paymentMethod);
        params.put("merchant_no", merchantNo);
        params.put("notify_url", notifyUrl == null ? props.getNotifyUrl() : notifyUrl);
        params.put("auto_capture", autoCapture ? "true" : "false");
        if (cardNo != null && !cardNo.isBlank()) {
            params.put("card_no", cardNo.trim());
            params.put("ecom", ecom ? "true" : "false");
        }
        if (expiry != null && !expiry.isBlank()) {
            params.put("card_expiry", expiry.trim());
        }
        if (channelCode != null && !channelCode.isBlank()) {
            params.put("channel_code", channelCode.trim());
        }
        return post("/trade/crossborder/precreate", params);
    }

    /**
     * 调用网关退款，退款单号用于幂等。
     */
    public Map<String, String> refund(String outTradeNo, String refundAmount, String outRequestNo) {
        Map<String, String> params = base("chaipay.trade.refund");
        params.put("out_trade_no", outTradeNo);
        params.put("refund_amount", refundAmount);
        params.put("out_request_no", outRequestNo);
        return post("/trade/refund", params);
    }

    /**
     * 下载指定日期的对账单原文。
     */
    public String bill(LocalDate billDate) {
        // 签名必须只覆盖「真正发出去的参数」：这里没有 charset/version，
        // 签了却不发，网关按收到的参数重拼串必然对不上
        Map<String, String> params = new LinkedHashMap<>();
        params.put("app_id", props.getAppId());
        params.put("method", "chaipay.data.bill.download");
        params.put("timestamp", LocalDateTime.now().format(TS));
        params.put("bill_date", billDate.toString());
        params.put("sign_type", "RSA2");
        params.put("sign", ChaipaySign.sign(params, props.getAppPrivateKey()));

        // 账单是 GET，签名要放进 query。Base64 里的 + / = 必须显式百分号编码：
        // 交给 UriComponentsBuilder 的 encode() 时 + 可能被当成空格，网关解出来就是坏签名
        String query = "app_id=" + enc(params.get("app_id"))
                + "&method=" + enc(params.get("method"))
                + "&timestamp=" + enc(params.get("timestamp"))
                + "&bill_date=" + enc(params.get("bill_date"))
                + "&sign_type=RSA2"
                + "&sign=" + enc(params.get("sign"));
        // 用 URI.create 直接给已编码好的地址：交给 RestClient 的 uri(String) 会按模板再编一次，
        // %2B 变 %252B，网关收到的签名字面量就成了带 % 的乱码
        String url = props.getGatewayUrl() + "/bill/download?" + query;
        return http.get().uri(URI.create(url)).retrieve().body(String.class);
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * 通知验签：平台公钥 + 原样收到的参数。业务侧不要在验签前读金额、状态。
     */
    public boolean verifyNotify(Map<String, String> params) {
        return ChaipaySign.verify(params, props.getChaipayPublicKey());
    }

    private Map<String, String> base(String method) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("app_id", props.getAppId());
        params.put("method", method);
        params.put("charset", "utf-8");
        params.put("version", "1.0");
        params.put("timestamp", LocalDateTime.now().format(TS));
        params.put("sign_type", "RSA2");
        return params;
    }

    private Map<String, String> post(String path, Map<String, String> params) {
        if (!props.isEnabled()) {
            throw new BizException("chaipay 通道未启用");
        }
        params.put("sign", ChaipaySign.sign(params, props.getAppPrivateKey()));

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        params.forEach(form::add);

        Map<String, String> response;
        try {
            response = http.post()
                    .uri(props.getGatewayUrl() + path)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, String>>() {
                    });
        } catch (Exception e) {
            // 网络/5xx 一律当「没查成」，不能当「没付」：交给上层用查单收敛
            throw new BizException("chaipay 网关调用失败：" + e.getMessage());
        }
        if (response == null) {
            throw new BizException("chaipay 网关返回空响应");
        }
        if (!"10000".equals(response.get("code"))) {
            throw new BizException("chaipay 返回失败：" + response.get("code") + " " + response.get("msg"));
        }
        if (response.containsKey("sign") && !ChaipaySign.verify(response, props.getChaipayPublicKey())) {
            throw new BizException("chaipay 响应验签失败，响应可能被篡改");
        }
        return response;
    }
}
