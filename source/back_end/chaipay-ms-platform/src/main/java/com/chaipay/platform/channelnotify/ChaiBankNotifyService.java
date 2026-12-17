package com.chaipay.platform.channelnotify;

import com.chaipay.channel.chaibank.ChaiBankProperties;
import com.chaipay.common.exception.BizException;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.service.DisputeFlowService;
import com.chaipay.dispute.service.DisputeService;
import com.chaipay.payment.entity.PaymentAttempt;
import com.chaipay.payment.repository.PaymentAttemptRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

/**
 * 银行反向通知的受理口。
 *
 * <p>四步，顺序不能换：验签 → 幂等 → 落库 → 分发。
 * 先验签再解析，避免被一条改过的报文带进业务；先落库再分发，
 * 分发失败还能按原文重放，而不是只在日志里留一行。
 *
 * <p>分发放在平台层，因为它要同时碰支付、争议、结算三个域；
 * 放到通道层会形成反向依赖。
 */
@Service
public class ChaiBankNotifyService {

    private static final Logger log = LoggerFactory.getLogger(ChaiBankNotifyService.class);

    private static final String SOURCE = "CHAIBANK";

    private final ObjectMapper json;
    private final ChannelNotifyLogMapper logs;
    private final DisputeService disputes;
    private final DisputeFlowService flows;
    private final PaymentAttemptRepository attempts;

    /** 银行公钥；没配就跳过验签，只记一次告警。 */
    private final PublicKey bankKey;

    public ChaiBankNotifyService(ObjectMapper json, ChannelNotifyLogMapper logs, DisputeService disputes,
                                 DisputeFlowService flows, PaymentAttemptRepository attempts,
                                 ChaiBankProperties properties) {
        this.json = json;
        this.logs = logs;
        this.disputes = disputes;
        this.flows = flows;
        this.attempts = attempts;
        this.bankKey = loadKey(properties.bankPublicKey());
        if (this.bankKey == null) {
            log.warn("未配置 chaibank.bank-public-key，入站通知不验签，仅限联调环境");
        }
    }

    /**
     * 受理一条银行通知。无论业务是否处理成功都返回 success，
     * 让银行停止重推；失败原因留在流水表里由运营重放。
     *
     * @param rawBody   原始报文
     * @param signature X-Bank-Signature
     * @param keyId     X-Bank-Key-Id
     * @param timestamp X-Bank-Timestamp
     * @return 固定 success
     */
    @Transactional
    public String receive(String rawBody, String signature, String keyId, String timestamp) {
        byte[] payload = rawBody == null ? new byte[0] : rawBody.getBytes(StandardCharsets.UTF_8);
        if (bankKey != null && !verify(payload, signature)) {
            log.warn("银行通知验签失败 keyId={} ts={}", keyId, timestamp);
            throw new BizException(HttpStatus.UNAUTHORIZED, "银行通知签名校验不通过");
        }
        JsonNode root = read(rawBody);
        if (root == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, "银行通知报文不是合法 JSON");
        }
        String eventId = text(root, "eventId");
        if (eventId == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, "银行通知缺少 eventId");
        }
        if (logs.findByEventId(eventId).isPresent()) {
            log.info("银行通知重复推送，直接应答 eventId={}", eventId);
            return "success";
        }

        ChannelNotifyLog record = new ChannelNotifyLog();
        record.setEventId(eventId);
        record.setEventType(text(root, "eventType"));
        record.setBizNo(text(root, "bizNo"));
        record.setSource(SOURCE);
        record.setPayload(rawBody);
        record.setStatus("RECEIVED");
        record.setCreatedAt(LocalDateTime.now());
        logs.insert(record);

        try {
            record.setStatus(handle(record.getEventType(), payloadOf(root)));
        } catch (RuntimeException e) {
            record.setStatus("FAILED");
            record.setErrorMsg(truncate(e.getMessage()));
            log.warn("银行通知处理失败 eventId={} type={} reason={}", eventId, record.getEventType(), e.getMessage());
        }
        logs.updateById(record);
        return "success";
    }

    /** 按事件类型分发，未识别的类型只留痕，不算失败。 */
    private String handle(String eventType, JsonNode data) {
        if (eventType == null) {
            return "IGNORED";
        }
        return switch (eventType) {
            case "CHARGEBACK.RAISED" -> handleChargebackRaised(data);
            default -> {
                log.info("未识别的银行事件类型，仅留痕 type={}", eventType);
                yield "IGNORED";
            }
        };
    }

    /**
     * 发卡行发起拒付：在平台侧建案并推到拒付阶段。
     *
     * <p>银行只给授权号，平台需要翻回支付单号——两者的关联点就是
     * {@code payment_attempt.channel_ref}，这也是对账时能逐笔对上的唯一凭据。
     */
    private String handleChargebackRaised(JsonNode data) {
        String authNo = text(data, "authNo");
        String reasonCode = text(data, "reasonCode");
        String chargebackNo = text(data, "chargebackNo");
        if (authNo == null) {
            return "IGNORED";
        }
        Optional<PaymentAttempt> attempt = attempts.findByChannelRef(authNo);
        if (attempt.isEmpty()) {
            log.warn("拒付通知找不到对应授权，无法建案 authNo={} chargebackNo={}", authNo, chargebackNo);
            return "IGNORED";
        }
        String intentNo = attempt.get().getIntentNo();
        Dispute dispute = disputes.open(intentNo, reasonCode);
        flows.escalateToChargeback(dispute.getDisputeNo(),
                "发卡行主动拒付 " + (chargebackNo == null ? "" : chargebackNo) + "，原因码 " + reasonCode);
        log.info("拒付建案完成 authNo={} intentNo={} disputeNo={}", authNo, intentNo, dispute.getDisputeNo());
        return "HANDLED";
    }

    private JsonNode payloadOf(JsonNode root) {
        JsonNode data = root.get("data");
        return data == null ? root : data;
    }

    private JsonNode read(String raw) {
        try {
            return json.readTree(raw);
        } catch (Exception e) {
            return null;
        }
    }

    private String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text == null || text.isBlank() ? null : text;
    }

    /** 银行用 SHA256withECDSA 签报文；不同语言默认编码不同，两种都试。 */
    private boolean verify(byte[] payload, String signature) {
        if (signature == null || signature.isBlank()) {
            return false;
        }
        try {
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(bankKey);
            verifier.update(payload);
            if (verifier.verify(Base64.getDecoder().decode(signature))) {
                return true;
            }
        } catch (Exception ignore) {
            // 落到 P1363 再试一次
        }
        try {
            Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
            verifier.initVerify(bankKey);
            verifier.update(payload);
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (Exception e) {
            return false;
        }
    }

    private static PublicKey loadKey(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        try {
            return KeyFactory.getInstance("EC")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (Exception e) {
            return null;
        }
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 500 ? text : text.substring(0, 500);
    }
}
