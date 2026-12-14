package com.chaipay.settlement.split.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.split.entity.SplitRecord;

import java.util.List;

/** 分账明细仓储。 */
public interface SplitRecordRepository extends BaseRepository<SplitRecord> {

    /** 某笔支付已产生的分账，幂等判断用。 */
    default List<SplitRecord> listByIntent(String intentNo) {
        return selectList(Wrappers.<SplitRecord>lambdaQuery()
                .eq(SplitRecord::getIntentNo, intentNo)
                .orderByAsc(SplitRecord::getId));
    }

    /** 最近分账明细。 */
    default List<SplitRecord> listRecent(String merchantNo, int limit) {
        var q = Wrappers.<SplitRecord>lambdaQuery();
        if (merchantNo != null && !merchantNo.isBlank()) {
            q.eq(SplitRecord::getMerchantNo, merchantNo);
        }
        return selectList(q.orderByDesc(SplitRecord::getId).last("LIMIT " + limit));
    }

    /** 待结算的分账明细，结算汇总用。 */
    default List<SplitRecord> listCreated(int limit) {
        return selectList(Wrappers.<SplitRecord>lambdaQuery()
                .eq(SplitRecord::getStatus, "CREATED")
                .orderByAsc(SplitRecord::getId)
                .last("LIMIT " + limit));
    }
}