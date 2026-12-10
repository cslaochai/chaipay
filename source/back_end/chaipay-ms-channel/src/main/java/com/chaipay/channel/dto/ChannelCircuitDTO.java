package com.chaipay.channel.dto;

/**
 * 通道熔断开关入参。
 *
 * @param open true 熔断（路由跳过该通道），false 恢复
 */
public record ChannelCircuitDTO(boolean open) {
}