package com.chaipay.platform.gateway;

import com.chaipay.common.exception.BizException;
import com.chaipay.open.gateway.ChaipayProperties;
import com.chaipay.open.gateway.ChaipaySign;
import com.chaipay.payment.dto.CreatePaymentDTO;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.payment.vo.PaymentDetailVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 跨境收单的开放平台入口：商户服务器按协议签名下单，验签通过后落成一张支付单。
 *
 * <p>为什么下单不放在运营台：交易发起只认商户私钥签名，这样「谁下的单」有密码学证据，
 * 运营台只做查询和后续动作（请款、退款、重试）。运营同学要造单，走 API 调试台，
 * 那里同样走签名，不会绕开协议。
 *
 * <p>为什么放在 platform 而不是 open：open 模块不依赖 payment（避免循环），
 * 而这条链路要直接调到 PaymentService；platform 同时依赖 open 与 payment，是唯一合适的位置。
 *
 * <p>协议与 ChaipayGatewayController 一致：form 表单进、JSON 出、成功 code=10000，
 * 响应体用平台私钥签名，客户端必须验签后再采信。
 */
@RestController
@RequestMapping("/openapi/chaipay/trade")
public class CrossBorderGatewayController {

    private static final Logger log = LoggerFactory.getLogger(CrossBorderGatewayController.class);

    private final PaymentService paymentService;
    private final ChaipayProperties props;

    public CrossBorderGatewayController(PaymentService paymentService, ChaipayProperties props) {
        this.paymentService = paymentService;
        this.props = props;
    }

    /**
     * 跨境下单：交易币种与结算币种可不同，不同则受理时自动锁汇。
     *
     * @param params 网关请求参数，必须带 app_id 与 sign
     * @return 网关响应参数
     */
    @PostMapping("/crossborder/precreate")
    public Map<String, String> precreate(@RequestParam Map<String, String> params) {
        return handle(() -> {
            verifySign(params);
            String outTradeNo = required(params, "out_trade_no");
            String totalAmount = required(params, "total_amount");
            String currency = upper(params.getOrDefault("currency", "CNY"), "CNY");
            String settleCurrency = upper(params.get("settle_currency"), null);
            long amountMinor = ChaipaySign.toMinor(totalAmount, currency);

            CreatePaymentDTO req = new CreatePaymentDTO(
                    required(params, "merchant_no"),
                    outTradeNo,
                    amountMinor,
                    currency,
                    settleCurrency,
                    blankToNull(params.get("fx_quote_no")),
                    blankToNull(params.get("country")),
                    upper(params.get("payment_method"), "CARD"),
                    blankToNull(params.get("card_bin")),
                    blankToNull(params.get("channel_code")),
                    blankToNull(params.get("card_no")),
                    blankToNull(params.get("card_expiry")),
                    bool(params.get("ecom"), true),
                    blankToNull(params.get("strategy")),
                    bool(params.get("auto_capture"), true),
                    bool(params.get("auto_retry"), true));

            // 幂等键带上网关前缀，跟直连内部接口的调用分开，避免撞键
            PaymentDetailVO detail = paymentService.create(req, "GWX-" + outTradeNo);
            return ok(describe(outTradeNo, detail.intent()));
        });
    }

    /**
     * 把支付单翻译成网关字段。金额一律用主单位字符串（"12.34"），跟请求侧对称。
     */
    private Map<String, String> describe(String outTradeNo, PaymentIntent intent) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("out_trade_no", outTradeNo);
        body.put("trade_no", intent.getIntentNo());
        body.put("trade_status", intent.getStatus().name());
        body.put("currency", intent.getCurrency());
        body.put("amount", ChaipaySign.toMajor(intent.getAmountMinor(), intent.getCurrency()));
        if (intent.getSettleCurrency() != null) {
            body.put("settle_currency", intent.getSettleCurrency());
            body.put("settle_amount", ChaipaySign.toMajor(intent.getSettleAmountMinor(), intent.getSettleCurrency()));
        }
        if (intent.getFxQuoteNo() != null) {
            body.put("fx_quote_no", intent.getFxQuoteNo());
        }
        if (intent.getFxRate() != null) {
            body.put("fx_rate", intent.getFxRate().stripTrailingZeros().toPlainString());
        }
        if (intent.getChannelCode() != null) {
            body.put("channel_code", intent.getChannelCode());
        }
        if (intent.getFailReason() != null) {
            body.put("fail_reason", intent.getFailReason());
        }
        return body;
    }

    // ---------------------------------------------------------------- 协议收发

    private void verifySign(Map<String, String> params) {
        if (!props.getAppId().equals(params.get("app_id"))) {
            throw new BizException("app_id 未开通");
        }
        if (!ChaipaySign.verify(params, props.getAppPublicKey())) {
            throw new BizException("验签失败，请检查应用私钥与签名原文");
        }
    }

    private Map<String, String> ok(Map<String, String> body) {
        Map<String, String> resp = new LinkedHashMap<>(body);
        resp.put("code", "10000");
        resp.put("msg", "success");
        resp.put("sign_type", "RSA2");
        resp.put("sign", ChaipaySign.sign(resp, props.getPlatformPrivateKey()));
        return resp;
    }

    private Map<String, String> handle(Supplier<Map<String, String>> action) {
        try {
            return action.get();
        } catch (BizException e) {
            return error("40004", e.getMessage());
        } catch (Exception e) {
            // 对外只回一句「系统异常」，是因为开放协议不能把堆栈吐给商户；
            // 但服务端必须留痕，否则像 MyBatisSystemException 这种 message 为 null 的包装异常
            // 在调用方看来永远只是「系统异常：null」，排查时无迹可查。
            log.error("chaipay 跨境网关处理失败", e);
            // message 为 null 时回异常类名，别再让调用方只看到一句「系统异常：null」
            String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return error("20000", "系统异常：" + detail);
        }
    }

    private Map<String, String> error(String code, String msg) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("msg", msg == null ? "Unknown error" : msg);
        m.put("sign_type", "RSA2");
        m.put("sign", ChaipaySign.sign(m, props.getPlatformPrivateKey()));
        return m;
    }

    private static String required(Map<String, String> params, String key) {
        String value = params.get(key);
        if (value == null || value.isBlank()) {
            throw new BizException("缺少必填参数：" + key);
        }
        return value.trim();
    }

    private static String upper(String value, String fallback) {
        String v = blankToNull(value);
        return v == null ? fallback : v.toUpperCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean bool(String value, boolean fallback) {
        String v = blankToNull(value);
        return v == null ? fallback : Boolean.parseBoolean(v);
    }
}