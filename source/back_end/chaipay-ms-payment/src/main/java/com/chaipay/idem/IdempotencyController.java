package com.chaipay.idem;

import com.chaipay.common.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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

    @GetMapping("/records")
    public ApiResult<List<IdempotencyRecord>> records(@RequestParam(required = false) String merchantNo,
                                                      @RequestParam(required = false) String status,
                                                      @RequestParam(defaultValue = "100") int limit) {
        List<IdempotencyRecord> source = (merchantNo == null || merchantNo.isBlank())
                ? repository.findAllByOrderByIdDesc()
                : repository.findByMerchantNoOrderByIdDesc(merchantNo);
        return ApiResult.ok(source.stream()
                .filter(r -> status == null || status.isBlank() || r.getStatus().equalsIgnoreCase(status))
                .limit(Math.max(1, Math.min(500, limit)))
                .toList());
    }
}
