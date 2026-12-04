package com.corridor.channel.adapter;

import com.corridor.channel.Channel;
import com.corridor.common.BizException;
import com.corridor.common.Enums;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 真实渠道适配器预留位：Stripe。
 * 只把「契约」写死——签名、幂等键透传、超时语义——真实 SDK 接入时不需要改动上层任何代码。
 * 未配置密钥时明确失败，不做静默降级。
 */
@Component
public class StripeAdapter implements ChannelAdapter {

    private final String apiKey;

    public StripeAdapter(@Value("${corridor.stripe.api-key:}") String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    public boolean supports(Channel channel) {
        return channel.getType() == Enums.ChannelType.CARD_ACQUIRER
                && channel.getCode().startsWith("STRIPE");
    }

    @Override
    public ChannelResponse authorize(Channel channel, ChannelRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Stripe 通道未配置 api-key，已跳过（真实接入只需实现本适配器）");
        }
        // 真实实现：POST https://api.stripe.com/v1/payment_intents
        // 把 attemptNo 作为 Idempotency-Key 透传，保证上游重试不会重复扣款
        throw new BizException(HttpStatus.NOT_IMPLEMENTED, "Stripe 适配器尚未启用");
    }

    @Override
    public ChannelAdapterMeta meta() {
        return new ChannelAdapterMeta("stripe", "2024-06-01", false);
    }
}
