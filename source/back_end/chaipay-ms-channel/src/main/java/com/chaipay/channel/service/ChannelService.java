package com.chaipay.channel.service;

import com.chaipay.channel.entity.Channel;
import com.chaipay.channel.repository.ChannelRepository;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 渠道配置服务：负责通道的查询、启停、熔断与注册。路由在选择通道前会调用这里拿到可用列表。
 */
@Service
public class ChannelService {

    private final ChannelRepository repository;

    public ChannelService(ChannelRepository repository) {
        this.repository = repository;
    }

    /** 全部通道，按优先级降序。 */
    public List<Channel> list() {
        return repository.findAllByOrderByPriorityDesc();
    }

    /**
     * 按编码取通道，不存在直接抛 404，避免上层拿到 null 后出现空指针。
     *
     * @param code 通道编码
     * @return 通道实体
     */
    public Channel require(String code) {
        return repository.findByCode(code)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "渠道不存在：" + code));
    }

    /**
     * 修改通道运行状态（ACTIVE / SUSPENDED / DOWN）。
     * 重新启用时顺手复位熔断，防止「状态恢复了但熔断没清」的隐形故障。
     *
     * @param code   通道编码
     * @param status 目标状态
     * @return 更新后的通道
     */
    @Transactional
    public Channel changeStatus(String code, String status) {
        Channel c = require(code);
        Enums.ChannelStatus target;
        try {
            target = Enums.ChannelStatus.valueOf(status.trim().toUpperCase());
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "无效的通道状态：" + status);
        }
        c.setStatus(target);
        // 重新启用时同时复位熔断，避免「恢复了但还熔断」的隐形故障
        if (target == Enums.ChannelStatus.ACTIVE) {
            c.setCircuitOpen(false);
        }
        return c;
    }

    /**
     * 手动开关熔断。
     *
     * @param code 通道编码
     * @param open true 熔断（路由跳过），false 恢复
     * @return 更新后的通道
     */
    @Transactional
    public Channel toggleCircuit(String code, boolean open) {
        Channel c = require(code);
        c.setCircuitOpen(open);
        return c;
    }
}