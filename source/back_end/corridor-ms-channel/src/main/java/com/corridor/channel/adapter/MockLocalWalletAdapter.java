package com.corridor.channel.adapter;

import com.corridor.channel.Channel;
import com.corridor.common.Enums;
import org.springframework.stereotype.Component;

/**
 * 模拟东南亚本地钱包（GrabPay / TrueMoney / DANA 一类）。
 * 本地钱包成本低、成功率高，但只覆盖本地币种，正是路由要权衡的典型场景。
 */
@Component
public class MockLocalWalletAdapter implements ChannelAdapter {

    @Override
    public boolean supports(Channel channel) {
        return channel.getType() == Enums.ChannelType.LOCAL_WALLET;
    }

    @Override
    public ChannelResponse authorize(Channel channel, ChannelRequest request) {
        double roll = MockCardAcquirerAdapter.noise(request.attemptNo(), 21);
        if (roll < 0.01) {
            return ChannelResponse.timeout("wallet provider timeout, outcome unknown");
        }
        double outcome = MockCardAcquirerAdapter.noise(request.attemptNo(), 33);
        if (outcome < channel.getAuthRate()) {
            return ChannelResponse.approved("wal_" + MockCardAcquirerAdapter.suffix(request.attemptNo()));
        }
        return ChannelResponse.declined("WALLET_DECLINED", "wallet balance insufficient or account limited");
    }

    @Override
    public ChannelAdapterMeta meta() {
        return new ChannelAdapterMeta("mock-local-wallet", "1.0", false);
    }
}
