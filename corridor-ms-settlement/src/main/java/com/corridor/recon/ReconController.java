package com.corridor.recon;

import com.corridor.common.ApiResult;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/recon")
public class ReconController {

    private final ReconService service;

    public ReconController(ReconService service) {
        this.service = service;
    }

    @PostMapping("/run")
    public ApiResult<ReconService.Summary> run(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(service.run(date == null ? LocalDate.now() : date));
    }

    @GetMapping
    public ApiResult<List<ReconRecord>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(service.list(date));
    }

    @GetMapping("/exceptions")
    public ApiResult<List<ReconRecord>> exceptions() {
        return ApiResult.ok(service.exceptions());
    }

    @PostMapping("/{reconId}/resolve")
    public ApiResult<ReconRecord> resolve(@PathVariable String reconId, @RequestBody(required = false) ResolveRequest request) {
        return ApiResult.ok(service.resolve(reconId, request == null ? null : request.remark()));
    }

    public record ResolveRequest(String remark) {
    }
}
