package com.corridor.channel.adapter;

import com.corridor.channel.Channel;

/**
 * 渠道适配层：路由只认「通道编码 + 币种 + 国家」，具体报文、签名、错误码翻译全在这里。
 * 换渠道不动业务代码，这就是把 SDK 隔离出去的价值。
 */
public interface ChannelAdapter {

    boolean supports(Channel channel);

    ChannelResponse authorize(Channel channel, ChannelRequest request);

    ChannelAdapterMeta meta();
}
