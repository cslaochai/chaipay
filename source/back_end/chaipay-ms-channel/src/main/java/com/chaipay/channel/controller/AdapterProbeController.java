package com.chaipay.channel.controller;

import com.chaipay.channel.adapter.AdapterRegistry;
import com.chaipay.channel.adapter.ChannelAdapter;
import com.chaipay.channel.adapter.ChannelAdapterMeta;
import com.chaipay.channel.entity.Channel;
import com.chaipay.channel.service.ChannelService;
import com.chaipay.common.base.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 适配器自检：排障时先看这里——某个通道到底由哪个适配器接、为什么没接上。
 */
@RestController
@RequestMapping("/api/dev/adapters")
public class AdapterProbeController {

    private final AdapterRegistry registry;

    public AdapterProbeController(AdapterRegistry registry) {
        this.registry = registry;
    }

    /**
     * 列出全部适配器，并按指定通道算出谁命中。
     *
     * @param channelCode 通道编码，如 CHAIBANK_CN
     * @return 适配器清单与命中结论
     */
    @GetMapping
    public ApiResult<Map<String, Object>> probe(@RequestParam(required = false) String channelCode) {
        Map<String, Object> data = new LinkedHashMap<>();
        List<String> names = new ArrayList<>();
        for (ChannelAdapterMeta meta : registry.metas()) {
            names.add(meta.name() + " " + meta.version());
        }
        data.put("adapters", names);
        if (channelCode != null && !channelCode.isBlank()) {
            Channel channel = new Channel();
            channel.setCode(channelCode);
            channel.setType(com.chaipay.common.enums.Enums.ChannelType.CARD_ACQUIRER);
            data.put("probeCode", channelCode);
            data.put("resolved", registry.resolve(channel).meta().name());
        }
        return ApiResult.ok(data);
    }
}