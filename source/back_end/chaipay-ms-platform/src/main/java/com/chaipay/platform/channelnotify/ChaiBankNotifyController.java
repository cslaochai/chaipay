package com.chaipay.platform.channelnotify;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 银行反向通知入口：发卡行主动把拒付等事件推给平台。
 *
 * <p>和运营台接口分开：这个口子走白名单，靠银行签名自证身份，不认 JWT。
 * 应答是裸文本 "success"，与渠道回调协议保持一致——银行只认这一个词，
 * 包成 ApiResult 会被判成失败并触发重推。
 */
@RestController
@RequestMapping("/api/channel/chaibank")
public class ChaiBankNotifyController {

    private final ChaiBankNotifyService service;

    public ChaiBankNotifyController(ChaiBankNotifyService service) {
        this.service = service;
    }

    /**
     * 接收银行事件。
     *
     * @param body      原始 JSON
     * @param signature X-Bank-Signature
     * @param keyId     X-Bank-Key-Id
     * @param timestamp X-Bank-Timestamp
     * @return success
     */
    @PostMapping(value = "/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public String notify(@RequestBody(required = false) String body,
                         @RequestHeader(value = "X-Bank-Signature", required = false) String signature,
                         @RequestHeader(value = "X-Bank-Key-Id", required = false) String keyId,
                         @RequestHeader(value = "X-Bank-Timestamp", required = false) String timestamp) {
        return service.receive(body, signature, keyId, timestamp);
    }
}
