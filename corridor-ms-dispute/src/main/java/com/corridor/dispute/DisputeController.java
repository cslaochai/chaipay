package com.corridor.dispute;

import com.corridor.common.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/disputes")
public class DisputeController {

    private final DisputeService service;

    public DisputeController(DisputeService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResult<Dispute> open(@RequestParam String intentNo,
                                   @RequestParam(required = false) String reasonCode) {
        return ApiResult.ok(service.open(intentNo, reasonCode));
    }

    @GetMapping
    public ApiResult<List<Dispute>> list() {
        return ApiResult.ok(service.list());
    }

    @PostMapping("/{disputeNo}/evidence")
    public ApiResult<Dispute> evidence(@PathVariable String disputeNo,
                                       @RequestBody(required = false) EvidenceRequest request) {
        return ApiResult.ok(service.submitEvidence(disputeNo, request == null ? null : request.note()));
    }

    @PostMapping("/{disputeNo}/resolve")
    public ApiResult<Dispute> resolve(@PathVariable String disputeNo, @RequestParam boolean won) {
        return ApiResult.ok(service.resolve(disputeNo, won));
    }

    @PostMapping("/{disputeNo}/accept")
    public ApiResult<Dispute> accept(@PathVariable String disputeNo) {
        return ApiResult.ok(service.accept(disputeNo));
    }

    public record EvidenceRequest(String note) {
    }
}
