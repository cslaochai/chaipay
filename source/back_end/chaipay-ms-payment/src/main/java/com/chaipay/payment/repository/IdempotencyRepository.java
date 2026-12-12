package com.chaipay.payment.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.payment.entity.IdempotencyRecord;

import java.util.List;
import java.util.Optional;

/**
 * 幂等记录仓储：(merchant_no, idem_key) 唯一，查询基本都按这两个字段。
 */
public interface IdempotencyRepository extends BaseRepository<IdempotencyRecord> {

    /** 按商户号 + 幂等键查询。 */
    default Optional<IdempotencyRecord> findByMerchantNoAndIdemKey(String merchantNo, String idemKey) {
        return Optional.ofNullable(selectOne(Wrappers.<IdempotencyRecord>lambdaQuery()
                .eq(IdempotencyRecord::getMerchantNo, merchantNo)
                .eq(IdempotencyRecord::getIdemKey, idemKey)));
    }

    /** 后台列表：新记录在前。 */
    default List<IdempotencyRecord> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<IdempotencyRecord>lambdaQuery()
                .orderByDesc(IdempotencyRecord::getId));
    }

    /** 某商户的幂等记录。 */
    default List<IdempotencyRecord> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<IdempotencyRecord>lambdaQuery()
                .eq(IdempotencyRecord::getMerchantNo, merchantNo)
                .orderByDesc(IdempotencyRecord::getId));
    }
}
