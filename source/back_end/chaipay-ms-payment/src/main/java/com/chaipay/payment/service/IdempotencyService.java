package com.chaipay.payment.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.payment.entity.IdempotencyRecord;
import com.chaipay.payment.repository.IdempotencyRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
/**
 * 幂等入口：负责「占位 / 命中 / 过期回收」三种判定，具体落库交给 {@link IdempotencyStore}。
 */
public class IdempotencyService {

    private final IdempotencyStore store;
    private final IdempotencyRepository repository;

    public IdempotencyService(IdempotencyStore store, IdempotencyRepository repository) {
        this.store = store;
        this.repository = repository;
    }

    /**
     * 返回 either 新建占位 或 命中已有记录。
     * 命中时：hash 不一致 → 409（同 key 不同请求）；已完成 → 回放；处理中 → 409（让客户端等待）。
     */
    public Claim begin(String merchantNo, String idemKey, String requestHash) {
        try {
            store.insertNew(merchantNo, idemKey, requestHash);
            return new Claim(true, null, null);
        } catch (DataIntegrityViolationException conflict) {
            IdempotencyRecord existing = repository.findByMerchantNoAndIdemKey(merchantNo, idemKey)
                    .orElseThrow(() -> new BizException(HttpStatus.CONFLICT, "幂等键冲突且无法读取原记录"));

            // 超过 24 小时有效期的 key 视为失效：回收占位、重新执行。
            // 不做过期判断的话，商户一年后拿同一个 key 重发，会被回放一笔早已过时的响应。
            if (existing.getExpiresAt() != null && existing.getExpiresAt().isBefore(LocalDateTime.now())) {
                try {
                    store.replaceExpired(existing.getId(), merchantNo, idemKey, requestHash);
                    return new Claim(true, null, null);
                } catch (DataIntegrityViolationException again) {
                    throw new BizException(HttpStatus.CONFLICT, "幂等键刚被并发请求重新占用，请稍后重试");
                }
            }

            if (!existing.getRequestHash().equals(requestHash)) {
                throw new BizException(HttpStatus.CONFLICT,
                        "幂等键已被不同请求内容占用（金额/币种/订单号不一致），拒绝执行");
            }
            if (!"COMPLETED".equals(existing.getStatus())) {
                throw new BizException(HttpStatus.CONFLICT, "同一幂等键的请求仍在处理中，请稍后重试");
            }
            return new Claim(false, existing.getResponseRef(), null);
        }
    }

    /**
     * 标记幂等键已完成，并记录可回放的业务单号。
     *
     * @param merchantNo 商户号
     * @param idemKey    幂等键
     * @param ref        首次执行产生的业务单号
     */
    public void complete(String merchantNo, String idemKey, String ref) {
        store.complete(merchantNo, idemKey, ref);
    }

    /**
     * 查询幂等记录，排查问题时用。
     *
     * @param merchantNo 商户号
     * @param idemKey    幂等键
     * @return 幂等记录，可能为空
     */
    public Optional<IdempotencyRecord> find(String merchantNo, String idemKey) {
        return repository.findByMerchantNoAndIdemKey(merchantNo, idemKey);
    }

    /**
     * 占位结果。
     *
     * @param created   是否拿到新的占位（false 表示命中已完成记录）
     * @param cachedRef 命中时可直接返回的业务单号
     * @param ignored   保留位，当前恒为 null
     */
    public record Claim(boolean created, String cachedRef, String ignored) {
    }
}
