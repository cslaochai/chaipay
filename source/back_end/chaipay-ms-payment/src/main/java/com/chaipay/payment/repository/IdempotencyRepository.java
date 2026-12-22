package com.chaipay.payment.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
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

    /**
     * 后台列表：条件与截断都下推，五十多万条记录不再整表加载。
     *
     * @param merchantNo 商户号，空则不过滤
     * @param status     状态，null 则不过滤
     * @param limit      返回条数
     * @return 幂等记录
     */
    default List<IdempotencyRecord> findRecent(String merchantNo, Enums.IdempotencyStatus status, int limit) {
        return selectList(Wrappers.<IdempotencyRecord>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), IdempotencyRecord::getMerchantNo, merchantNo)
                .eq(status != null, IdempotencyRecord::getStatus, status)
                .orderByDesc(IdempotencyRecord::getId)
                .last("LIMIT " + limit));
    }

    /**
     * 后台列表分页：五十多万条记录，只取当前页，总数由库统计。
     *
     * @param merchantNo 商户号，空则不过滤
     * @param status     状态，null 则不过滤
     * @param page       分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<IdempotencyRecord> page(
            String merchantNo, Enums.IdempotencyStatus status,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<IdempotencyRecord> page) {
        return selectPage(page, Wrappers.<IdempotencyRecord>lambdaQuery()
                .eq(merchantNo != null && !merchantNo.isBlank(), IdempotencyRecord::getMerchantNo, merchantNo)
                .eq(status != null, IdempotencyRecord::getStatus, status)
                .orderByDesc(IdempotencyRecord::getId));
    }
}
