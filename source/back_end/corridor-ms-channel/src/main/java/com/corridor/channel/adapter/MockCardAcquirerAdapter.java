package com.corridor.channel.adapter;

import com.corridor.channel.Channel;
import com.corridor.common.Enums;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 模拟卡收单行。用 attemptNo 做确定性散列，保证「同一次尝试重放结果一致」，
 * 便于演示与回归测试；真实实现替换为收单行 ISO8583 / REST 报文。
 */
@Component
public class MockCardAcquirerAdapter implements ChannelAdapter {

    private static final List<String> DECLINE_CODES = List.of(
            "51", "05", "14", "54", "61", "91");

    @Override
    public boolean supports(Channel channel) {
        return channel.getType() == Enums.ChannelType.CARD_ACQUIRER
                && !channel.getCode().startsWith("STRIPE");
    }

    @Override
    public ChannelResponse authorize(Channel channel, ChannelRequest request) {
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

    static double noise(String seed, int salt) {
        int h = (seed + "#" + salt).hashCode();
        return Math.floorMod(h, 10_000) / 10_000.0;
    }

    static String suffix(String value) {
        return value.length() <= 10 ? value : value.substring(value.length() - 10);
    }

    @Override
    public ChannelAdapterMeta meta() {
        return new ChannelAdapterMeta("mock-card-acquirer", "1.0", false);
    }
}
