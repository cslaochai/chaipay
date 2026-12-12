package com.chaipay.fx.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.fx.entity.FxDeal;

import java.util.List;
import java.util.Optional;

/**
 * 换汇成交仓储：按成交号、报价号反查，按时间倒序列表。
 */
public interface FxDealRepository extends BaseRepository<FxDeal> {

    /** 按成交号查询。 */
    default Optional<FxDeal> findByDealNo(String dealNo) {
        return Optional.ofNullable(selectOne(Wrappers.<FxDeal>lambdaQuery()
                .eq(FxDeal::getDealNo, dealNo)));
    }

    /** 一张报价最多成交一次，按报价号反查用于防重复成交。 */
    default Optional<FxDeal> findByQuoteNo(String quoteNo) {
        return Optional.ofNullable(selectOne(Wrappers.<FxDeal>lambdaQuery()
                .eq(FxDeal::getQuoteNo, quoteNo)
                .orderByDesc(FxDeal::getId)
                .last("LIMIT 1")));
    }

    /** 最近成交，页面列表用。 */
    default List<FxDeal> findRecent(int limit) {
        int size = Math.min(Math.max(limit, 1), 200);
        return selectList(Wrappers.<FxDeal>lambdaQuery()
                .orderByDesc(FxDeal::getId)
                .last("LIMIT " + size));
    }
}