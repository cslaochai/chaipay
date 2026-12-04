package com.corridor.channel;

import com.corridor.common.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/channels")
public class ChannelController {

    private final ChannelService service;

    public ChannelController(ChannelService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<List<Channel>> list() {
        return ApiResult.ok(service.list());
    }

    @PatchMapping("/{code}/status")
    public ApiResult<Channel> status(@PathVariable String code, @RequestBody StatusRequest request) {
        return ApiResult.ok(service.changeStatus(code, request.status()));
    }

    @PatchMapping("/{code}/circuit")
    public ApiResult<Channel> circuit(@PathVariable String code, @RequestBody CircuitRequest request) {
        return ApiResult.ok(service.toggleCircuit(code, request.open()));
    }

    public record StatusRequest(String status) {
    }

    public record CircuitRequest(boolean open) {
    }
}
