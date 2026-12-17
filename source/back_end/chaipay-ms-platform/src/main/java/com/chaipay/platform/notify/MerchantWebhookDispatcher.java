package com.chaipay.platform.notify;

import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.repository.MerchantRepository;
import com.chaipay.outbox.OutboxDispatcher;
import com.chaipay.outbox.OutboxEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 商户回调投递：把外盒里的交易事件真正 POST 到商户 webhook，带 HMAC 签名与退避重试。
 *
 * <p>三个取舍：
 * 一是「没配回调地址不算失败」，否则这类事件会把外盒队列堵死；
 * 二是「签名密钥现查现用」，商户换密钥后下一次投递立刻生效；
 * 三是「退避在进程内」，失败后 10s、20s、40s 递增到 30 分钟封顶，
 * 重启会丢掉退避窗口但不会丢事件——事件仍在外盒里等下一轮。
 */
@Component
public class MerchantWebhookDispatcher implements OutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(MerchantWebhookDispatcher.class);

    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private static final long MAX_BACKOFF_SECONDS = 1800;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private final MerchantRepository merchants;
    private final ObjectMapper json;

    /** 事件号 → 下次可重试时间戳（毫秒），避免失败后 5 秒一轮把商户打出雪崩 */
    private final Map<String, Long> nextAttempt = new ConcurrentHashMap<>();

    public MerchantWebhookDispatcher(MerchantRepository merchants, ObjectMapper json) {
        this.merchants = merchants;
        this.json = json;
    }

    @Override
    public boolean handles(String eventType) {
        return eventType != null && (eventType.startsWith("payment.") || eventType.startsWith("refund."));
    }

    @Override
    public Delivery dispatch(OutboxEvent event) {
        long now = System.currentTimeMillis();
        if (event.getRetryCount() <= 0) {
            // 人工重投会把重试次数清零，进程内的退避窗口一并作废，否则要白等半小时
            nextAttempt.remove(event.getEventId());
        }
        Long due = nextAttempt.get(event.getEventId());
        if (due != null && due > now) {
            // 退避窗口内本轮不投，事件留在 PENDING，但不计重试次数
            return Delivery.DEFER;
        }

        String merchantNo = merchantNoOf(event.getPayload());
        Merchant merchant = merchantNo == null ? null : merchants.findByMerchantNo(merchantNo).orElse(null);
        if (merchant == null || isBlank(merchant.getWebhookUrl())) {
            log.info("webhook skip: 商户未配置回调 merchantNo={} eventId={}", merchantNo, event.getEventId());
            nextAttempt.remove(event.getEventId());
            return Delivery.SENT;
        }

        Outcome result = post(merchant, event);
        if (result.success()) {
            nextAttempt.remove(event.getEventId());
            log.info("webhook ok merchantNo={} eventId={} type={} {}", merchantNo,
                    event.getEventId(), event.getEventType(), result.summary());
            return Delivery.SENT;
        }

        long backoff = Math.min(10L << Math.min(event.getRetryCount(), 8), MAX_BACKOFF_SECONDS);
        nextAttempt.put(event.getEventId(), now + backoff * 1000);
        log.warn("webhook failed merchantNo={} eventId={} retry={} backoff={}s {}",
                merchantNo, event.getEventId(), event.getRetryCount(), backoff, result.summary());
        return Delivery.RETRY;
    }

    /** 真发一次，任何异常都收敛成失败结果，不让异常冒到中继层。 */
    private Outcome post(Merchant merchant, OutboxEvent event) {
        long ts = System.currentTimeMillis() / 1000;
        String signature = sign(merchant.getApiSecret(), event.getEventId() + "." + ts + "." + event.getPayload());
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(merchant.getWebhookUrl()))
                    .timeout(TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("X-Chaipay-Event-Id", event.getEventId())
                    .header("X-Chaipay-Event-Type", event.getEventType())
                    .header("X-Chaipay-Timestamp", Long.toString(ts))
                    .header("X-Chaipay-Signature", "v1=" + signature)
                    .POST(HttpRequest.BodyPublishers.ofString(event.getPayload(), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
            return new Outcome(ok, truncate("HTTP " + response.statusCode() + " " + response.body()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Outcome(false, "interrupted");
        } catch (Exception e) {
            return new Outcome(false, truncate(e.getClass().getSimpleName() + ": " + e.getMessage()));
        }
    }

    /** HMAC-SHA256：商户用同一份 api_secret 重算即可确认报文来自平台。 */
    private String sign(String secret, String content) {
        if (isBlank(secret)) {
            return "";
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            log.warn("webhook sign failed: {}", e.toString());
            return "";
        }
    }

    private String merchantNoOf(String payload) {
        if (isBlank(payload)) {
            return null;
        }
        try {
            JsonNode node = json.readTree(payload);
            JsonNode merchantNo = node.get("merchantNo");
            return merchantNo == null ? null : merchantNo.asText();
        } catch (Exception e) {
            return null;
        }
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 200 ? text : text.substring(0, 200);
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** 一次 HTTP 投递的结果。 */
    private record Outcome(boolean success, String summary) {
    }
}