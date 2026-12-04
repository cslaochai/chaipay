package com.corridor.channel;

import com.corridor.common.BizException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ChannelService {

    private final ChannelRepository repository;

    public ChannelService(ChannelRepository repository) {
        this.repository = repository;
    }

    public List<Channel> list() {
        return repository.findAllByOrderByPriorityDesc();
    }

    public Channel require(String code) {
        return repository.findByCode(code)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "渠道不存在：" + code));
    }

    @Transactional
    public Channel changeStatus(String code, String status) {
        Channel c = require(code);
        c.setStatus(status.toUpperCase());
        // 重新启用时同时复位熔断，避免「恢复了但还熔断」的隐形故障
        if ("ACTIVE".equalsIgnoreCase(status)) {
            c.setCircuitOpen(false);
        }
        return c;
    }

    @Transactional
    public Channel toggleCircuit(String code, boolean open) {
        Channel c = require(code);
        c.setCircuitOpen(open);
        return c;
    }

    @Transactional
    public Channel register(Channel channel) {
        return repository.save(channel);
    }
}
