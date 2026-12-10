package com.chaipay.channel.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 通道启停入参。
 *
 * @param status 目标状态：ACTIVE / SUSPENDED / DOWN
 */
public record ChannelStatusDTO(@NotBlank(message = "请选择通道状态") String status) {
}