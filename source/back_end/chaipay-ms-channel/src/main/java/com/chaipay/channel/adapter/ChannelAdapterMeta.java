package com.chaipay.channel.adapter;

/**
 * 适配器元信息。
 *
 * @param name            适配器名称，如 mock-card-acquirer
 * @param version         对接的上游接口版本
 * @param productionReady 是否已具备生产能力（模拟实现一律 false）
 */
public record ChannelAdapterMeta(String name, String version, boolean productionReady) {
}