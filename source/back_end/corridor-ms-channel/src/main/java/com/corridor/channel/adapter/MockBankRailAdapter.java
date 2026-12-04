package com.corridor.channel.adapter;

import com.corridor.channel.Channel;
import com.corridor.common.Enums;
import org.springframework.stereotype.Component;

/**
 * 模拟银行本地清算通道（SEPA / FPS / 本地 RTGS）。
 * 特点：成功率高、成本低，但结算慢（T+1/T+2），适合大额 B2B。
 */
@Component
public class MockBankRailAdapter implements ChannelAdapter {

    @Override
    public boolean supports(Channel channel) {
        return channel.getType() == Enums.ChannelType.BANK_RAIL;
    }

    @Override
    public ChannelResponse authorize(Channel channel, ChannelRequest request) {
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

    @Override
    public ChannelAdapterMeta meta() {
        return new ChannelAdapterMeta("mock-bank-rail", "1.0", false);
    }
}
