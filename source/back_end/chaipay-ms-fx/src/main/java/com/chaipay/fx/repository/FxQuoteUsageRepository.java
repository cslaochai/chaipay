package com.chaipay.fx.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.fx.entity.FxQuoteUsage;

import java.util.List;
import java.util.Optional;

/** 报价使用仓储。 */
public interface FxQuoteUsageRepository extends BaseRepository<FxQuoteUsage> {

    /** 某业务单号用过的报价（幂等键：报价号 + 业务单号）。 */
    default Optional<FxQuoteUsage> findByQuoteAndRef(String quoteNo, String refNo) {
        return Optional.ofNullable(selectOne(Wrappers.<FxQuoteUsage>lambdaQuery()
                .eq(FxQuoteUsage::getQuoteNo, quoteNo)
                .eq(FxQuoteUsage::getRefNo, refNo)
                .last("LIMIT 1")));
    }

    /** 某报价的全部使用记录。 */
    default List<FxQuoteUsage> findByQuoteNo(String quoteNo) {
        return selectList(Wrappers.<FxQuoteUsage>lambdaQuery()
                .eq(FxQuoteUsage::getQuoteNo, quoteNo)
                .orderByAsc(FxQuoteUsage::getId));
    }

    /** 某业务单号的报价使用记录。 */
    default List<FxQuoteUsage> findByRefNo(String refNo) {
        return selectList(Wrappers.<FxQuoteUsage>lambdaQuery()
                .eq(FxQuoteUsage::getRefNo, refNo));
    }
}
