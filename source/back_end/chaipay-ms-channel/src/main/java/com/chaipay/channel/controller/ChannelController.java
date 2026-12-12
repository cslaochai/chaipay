package com.chaipay.channel.controller;

import com.chaipay.channel.dto.ChannelCircuitDTO;
import com.chaipay.channel.dto.ChannelStatusDTO;
import com.chaipay.channel.entity.Channel;
import com.chaipay.channel.service.ChannelService;
import com.chaipay.common.base.ApiResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 通道管理接口：后台渠道页的列表、启停、熔断开关。
 */
@RestController
@RequestMapping("/api/channels")
public class ChannelController {

    private final ChannelService service;

    public ChannelController(ChannelService service) {
        this.service = service;
    }

    /**
     * 通道列表，按优先级降序。
     *
     * @return 全部通道配置
     */
    @GetMapping
    @PreAuthorize("hasAuthority('channel:view')")
    public ApiResult<List<Channel>> list() {
        return ApiResult.ok(service.list());
    }

    /**
     * 修改通道运行状态。
     *
     * @param code    通道编码
     * @param request 目标状态
     * @return 更新后的通道
     */
    @PatchMapping("/{code}/status")
    @PreAuthorize("hasAuthority('channel:edit')")
    public ApiResult<Channel> status(@PathVariable String code, @Valid @RequestBody ChannelStatusDTO request) {
        return ApiResult.ok(service.changeStatus(code, request.status()));
    }

    /**
     * 手动开关通道熔断。
     *
     * @param code    通道编码
     * @param request 熔断开关
     * @return 更新后的通道
     */
    @PatchMapping("/{code}/circuit")
    @PreAuthorize("hasAuthority('channel:edit')")
    public ApiResult<Channel> circuit(@PathVariable String code, @Valid @RequestBody ChannelCircuitDTO request) {
        return ApiResult.ok(service.toggleCircuit(code, request.open()));
    }
}