package com.chaipay.channel.adapter;

import com.chaipay.channel.entity.Channel;
import com.chaipay.common.enums.Enums;
import org.springframework.stereotype.Component;

/**
 * 模拟东南亚本地钱包（GrabPay / TrueMoney / DANA 一类）。
 * 本地钱包成本低、成功率高，但只覆盖本地币种，正是路由要权衡的典型场景。
 */
@Component
public class MockLocalWalletAdapter implements ChannelAdapter {

    /** 上游往返耗时：等的是钱包方，不是平台自己 */
    private final MockUpstreamLatency latency;

    public MockLocalWalletAdapter(MockUpstreamLatency latency) {
        this.latency = latency;
    }

    /** 只处理本地钱包类型的通道。 */
    @Override
    public boolean supports(Channel channel) {
        return channel.getType() == Enums.ChannelType.LOCAL_WALLET;
    }

    /** 模拟钱包扣款：1% 概率超时，其余按通道成功率返回成功或余额不足。 */
    @Override
    public ChannelResponse authorize(Channel channel, ChannelRequest request) {
        latency.authorize();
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

    /** 适配器标识。 */
    @Override
    public ChannelAdapterMeta meta() {
        return new ChannelAdapterMeta("mock-local-wallet", "1.0", false);
    }
}