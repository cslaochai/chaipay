package com.chaipay.channel.adapter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 模拟上游机构的处理时延。
 *
 * <p>{@link MockCardAcquirerAdapter} 这几个类扮演的是「外面的发卡行 / 钱包 / 银行」，
 * 真正拿真实通道时，这一跳要等对方处理：发卡行授权 1~3 秒，钱包扣款 1~2 秒，
 * 银行受理更慢。所以等待放在这一层——等的是对手方，不是平台自己。
 * 平台的订单、风控、账本、清算代码里不写任何 sleep，链路该多快就多快。
 *
 * <p>这和接真通道时的形态也对得上：这里换成 HTTP 客户端，等待就是网络与对方的耗时，
 * 上层一行都不用改。压测或批量灌数时把 {@code chaipay.mock.upstream-latency.enabled}
 * 关掉，立刻回到毫秒级。
 */
@Component
public class MockUpstreamLatency {

    private final boolean enabled;
    private final int minMs;
    private final int maxMs;

    public MockUpstreamLatency(
            @Value("${chaipay.mock.upstream-latency.enabled:true}") boolean enabled,
            @Value("${chaipay.mock.upstream-latency.min-ms:900}") int minMs,
            @Value("${chaipay.mock.upstream-latency.max-ms:2400}") int maxMs) {
        this.enabled = enabled;
        this.minMs = minMs;
        this.maxMs = maxMs;
    }

    /**
     * 等一次上游往返。
     *
     * <p>中断就地复位中断位，不把异常往业务里抛：这里只是模拟耗时，不影响任何结论。
     */
    public void authorize() {
        if (!enabled || maxMs <= 0) {
            return;
        }
        int low = Math.max(0, Math.min(minMs, maxMs));
        int high = Math.max(low, maxMs);
        int ms = low == high ? low : ThreadLocalRandom.current().nextInt(low, high + 1);
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
