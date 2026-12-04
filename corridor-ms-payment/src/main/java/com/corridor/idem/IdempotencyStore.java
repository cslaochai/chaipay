package com.corridor.idem;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 独立事务写入幂等占位。必须是独立 bean：REQUIRES_NEW 走代理才生效，
 * 这样唯一键冲突回滚的只是占位事务，不会把外层支付事务一起标记为 rollback-only。
 */
@Component
public class IdempotencyStore {

    private final IdempotencyRepository repository;

    public IdempotencyStore(IdempotencyRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insertNew(String merchantNo, String idemKey, String requestHash) {
        IdempotencyRecord record = new IdempotencyRecord();
        record.setMerchantNo(merchantNo);
        record.setIdemKey(idemKey);
        record.setRequestHash(requestHash);
        record.setStatus("IN_PROGRESS");
        repository.saveAndFlush(record);
    }

    /**
     * 过期键回收：删掉旧占位并重新占用。
     * 删除和插入放在同一个独立事务里，否则旧行还没提交删除，新插入会撞唯一约束。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void replaceExpired(Long id, String merchantNo, String idemKey, String requestHash) {
        repository.deleteById(id);
        repository.flush();
        insertNew(merchantNo, idemKey, requestHash);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(String merchantNo, String idemKey, String responseRef) {
        repository.findByMerchantNoAndIdemKey(merchantNo, idemKey).ifPresent(r -> {
            r.setStatus("COMPLETED");
            r.setResponseRef(responseRef);
            repository.save(r);
        });
    }
}
