package com.chaipay.channel.adapter;

import com.chaipay.channel.entity.Channel;
import com.chaipay.common.enums.Enums;
import org.springframework.stereotype.Component;

/**
 * 模拟银行本地清算通道（SEPA / FPS / 本地 RTGS）。
 * 特点：成功率高、成本低，但结算慢（T+1/T+2），适合大额 B2B。
 */
@Component
public class MockBankRailAdapter implements ChannelAdapter {

    /** 上游往返耗时：等的是银行受理，不是平台自己 */
    private final MockUpstreamLatency latency;

    public MockBankRailAdapter(MockUpstreamLatency latency) {
        this.latency = latency;
    }

    /** 只处理 BANK_RAIL 类型的通道。 */
    @Override
    public boolean supports(Channel channel) {
        return channel.getType() == Enums.ChannelType.BANK_RAIL;
    }

    /**
     * 模拟银行受理：3% 概率回执超时，其余按通道成功率判定成功或退汇。
     * 成功时用 channelRef 承载银行回执号，后续对账靠它匹配。
     */
    @Override
    public ChannelResponse authorize(Channel channel, ChannelRequest request) {
        latency.authorize();
        double roll = MockCardAcquirerAdapter.noise(request.attemptNo(), 41);
        if (roll < 0.03) {
            return ChannelResponse.timeout("bank rail ack timeout, pending confirmation");
        }
        double outcome = MockCardAcquirerAdapter.noise(request.attemptNo(), 53);
        if (outcome < channel.getAuthRate()) {
            // 银行通道常用「受理成功、异步到账」，这里用 channelRef 承载回执号
            return ChannelResponse.approved("bnk_" + MockCardAcquirerAdapter.suffix(request.attemptNo()));
        }
        return ChannelResponse.declined("ACCOUNT_CLOSED", "beneficiary account unavailable");
    }

    /** 适配器标识。 */
    @Override
    public ChannelAdapterMeta meta() {
        return new ChannelAdapterMeta("mock-bank-rail", "1.0", false);
    }
}