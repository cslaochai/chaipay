package com.chaipay.open.wallet.trade.controller;

import com.chaipay.open.wallet.trade.service.ChaipayService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 渠道异步通知入口：渠道把付款结果推给我们，属于入站回调。
 *
 * <p>和运营台的 /api/chaipay/** 分开：那个口子带 JWT 和权限点，这个口子走白名单、
 * 靠渠道签名自证。协议只认 "success" 这一个词，所以应答是裸文本，
 * 包成 ApiResult 会被渠道判成失败，触发 2s/4s/8s 重推。
 */
@RestController
@RequestMapping("/api/chaipay")
public class ChaipayNotifyController {

    private final ChaipayService chaipay;

    public ChaipayNotifyController(ChaipayService chaipay) {
        this.chaipay = chaipay;
    }

    /**
     * 异步通知入口。平台只认 "success" 这一个词，收到别的会按 2s/4s/8s 重试。
     *
     * @param params 渠道推上来的表单参数
     * @return "success" 表示已受理
     */
    @PostMapping(value = "/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public String notify(@RequestParam Map<String, String> params) {
        return chaipay.notify(params);
    }
}
