package com.chaipay.channel.adapter;

import com.chaipay.channel.Channel;
import com.chaipay.common.BizException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AdapterRegistry {

    private final List<ChannelAdapter> adapters;

    public AdapterRegistry(List<ChannelAdapter> adapters) {
        this.adapters = adapters;
    }

    public ChannelAdapter resolve(Channel channel) {
        return adapters.stream()
                .filter(a -> a.supports(channel))
                .findFirst()
                .orElseThrow(() -> new BizException(HttpStatus.BAD_REQUEST,
                        "没有匹配的渠道适配器：" + channel.getCode()));
    }

    public List<ChannelAdapterMeta> metas() {
        return adapters.stream().map(ChannelAdapter::meta).toList();
    }
}
