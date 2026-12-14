package com.chaipay.channel.adapter;

import com.chaipay.channel.entity.Channel;
import com.chaipay.common.exception.BizException;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 适配器注册表：Spring 收集所有 {@link ChannelAdapter} 实现，按通道属性挑选对应实现。
 * 上层只跟接口打交道，新增渠道只需加一个 @Component，不用改任何路由代码。
 */
@Component
public class AdapterRegistry {

    private static final Logger log = LoggerFactory.getLogger(AdapterRegistry.class);

    private final List<ChannelAdapter> adapters;

    public AdapterRegistry(List<ChannelAdapter> adapters) {
        this.adapters = adapters;
    }

    /**
     * 为指定通道选出适配器；没有匹配实现说明配置了未知通道类型，直接报 400 而不是静默失败。
     *
     * @param channel 通道配置
     * @return 能处理该通道的适配器
     */
    public ChannelAdapter resolve(Channel channel) {
        ChannelAdapter chosen = adapters.stream()
                .filter(a -> a.supports(channel))
                .findFirst()
                .orElseThrow(() -> new BizException(HttpStatus.BAD_REQUEST,
                        "没有匹配的渠道适配器：" + channel.getCode()));
        log.debug("通道 {} 命中适配器 {}", channel.getCode(), chosen.meta().name());
        return chosen;
    }

    /** 列出全部适配器的元信息，后台用来展示「当前接了哪些渠道实现」。 */
    public List<ChannelAdapterMeta> metas() {
        return adapters.stream().map(ChannelAdapter::meta).toList();
    }
}