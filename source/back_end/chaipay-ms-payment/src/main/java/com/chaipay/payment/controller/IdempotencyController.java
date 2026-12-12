package com.chaipay.payment.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.payment.entity.IdempotencyRecord;
import com.chaipay.payment.repository.IdempotencyRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 幂等记录查询。运营排查「同一笔订单被扣了两次」时，先确认商户到底带没带同一个 key，
 * 以及第一次请求有没有正常落地（IN_PROGRESS 卡住也是故障）。
 */
@RestController
@RequestMapping("/api/idem")
public class IdempotencyController {

    private final IdempotencyRepository repository;

    public IdempotencyController(IdempotencyRepository repository) {
        this.repository = repository;
    }

    /**
     * 幂等记录列表：用于排查重复扣款与卡在 IN_PROGRESS 的请求。
     *
     * @param merchantNo 商户号，可空
     * @param status     幂等状态，可空
     * @param limit      返回条数，1~500
     * @return 幂等记录列表
     */
    @GetMapping("/records")
    @PreAuthorize("hasAuthority('payment:view')")
    public ApiResult<List<IdempotencyRecord>> records(@RequestParam(required = false) String merchantNo,
                                                      @RequestParam(required = false) String status,
                                                      @RequestParam(defaultValue = "100") int limit) {
        Enums.IdempotencyStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = Enums.IdempotencyStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ApiResult.ok(List.of());
            }
        }
        return ApiResult.ok(repository.findRecent(merchantNo, parsed, Math.max(1, Math.min(500, limit))));
    }
}