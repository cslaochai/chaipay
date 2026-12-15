package com.chaipay.channel.adapter;

import com.chaipay.channel.entity.Channel;
import com.chaipay.common.enums.Enums;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 模拟卡收单行。用 attemptNo 做确定性散列，保证「同一次尝试重放结果一致」，
 * 便于演示与回归测试；真实实现替换为收单行 ISO8583 / REST 报文。
 */
@Component
public class MockCardAcquirerAdapter implements ChannelAdapter {

    /** 常见的卡组织拒绝码：余额不足、需联系发卡行、卡号无效等。 */
    private static final List<String> DECLINE_CODES = List.of(
            "51", "05", "14", "54", "61", "91");

    /** 上游往返耗时：等的是发卡行，不是平台自己 */
    private final MockUpstreamLatency latency;

    public MockCardAcquirerAdapter(MockUpstreamLatency latency) {
        this.latency = latency;
    }

    /** 卡收单通道，排除已单独实现的 Stripe 与 ChaiBank 直连通道。 */
    @Override
    public boolean supports(Channel channel) {
        return channel.getType() == Enums.ChannelType.CARD_ACQUIRER
                && !channel.getCode().startsWith("STRIPE")
                && !channel.getCode().startsWith("CHAIBANK");
    }

    /**
     * 模拟授权：2% 概率超时，3% 概率触发 3DS，其余按通道成功率返回成功或拒绝码。
     */
    @Override
    public ChannelResponse authorize(Channel channel, ChannelRequest request) {
        latency.authorize();
        double roll = noise(request.attemptNo(), 7);
        if (roll < 0.02) {
            return ChannelResponse.timeout("upstream timeout after 30s, outcome unknown");
        }
        if (roll < 0.05) {
            return ChannelResponse.threeDs("3ds_" + suffix(request.attemptNo()));
        }
        double outcome = noise(request.attemptNo(), 13);
        if (outcome < channel.getAuthRate()) {
            return ChannelResponse.approved("ch_" + suffix(request.attemptNo()));
        }
        String code = DECLINE_CODES.get(Math.floorMod(request.attemptNo().hashCode(), DECLINE_CODES.size()));
        return ChannelResponse.declined(code, "issuer declined, code " + code);
    }

    /**
     * 确定性伪随机：同一 attemptNo + salt 永远得到同一个 0~1 之间的值，
     * 这样重放、补单、回归测试的渠道表现完全可复现。
     */
    static double noise(String seed, int salt) {
        int h = (seed + "#" + salt).hashCode();
        return Math.floorMod(h, 10_000) / 10_000.0;
    }

    /** 取尾部 10 位作为渠道流水后缀，避免上游流水号过长。 */
    static String suffix(String value) {
        return value.length() <= 10 ? value : value.substring(value.length() - 10);
    }

    /** 适配器标识。 */
    @Override
    public ChannelAdapterMeta meta() {
        return new ChannelAdapterMeta("mock-card-acquirer", "1.0", false);
    }
}