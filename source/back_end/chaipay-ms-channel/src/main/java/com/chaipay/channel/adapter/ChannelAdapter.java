package com.chaipay.channel.adapter;

import com.chaipay.channel.entity.Channel;

/**
 * 渠道适配层：路由只认「通道编码 + 币种 + 国家」，具体报文、签名、错误码翻译全在这里。
 * 换渠道不动业务代码，这就是把 SDK 隔离出去的价值。
 */
public interface ChannelAdapter {

    /** 判断本适配器是否负责该通道（一般按 channel.type + code 前缀）。 */
    boolean supports(Channel channel);

    /** 发起授权：返回渠道的标准化结果，超时与 3DS 由适配器翻译成统一状态。 */
    ChannelResponse authorize(Channel channel, ChannelRequest request);

    /** 适配器元信息，用于后台展示与排障。 */
    ChannelAdapterMeta meta();
}