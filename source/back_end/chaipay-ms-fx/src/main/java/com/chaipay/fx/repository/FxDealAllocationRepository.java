package com.chaipay.fx.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.fx.entity.FxDealAllocation;

import java.util.List;
import java.util.Optional;

/** 成交分摊仓储。 */
public interface FxDealAllocationRepository extends BaseRepository<FxDealAllocation> {

    /** 某成交的全部分摊。 */
    default List<FxDealAllocation> findByDealNo(String dealNo) {
        return selectList(Wrappers.<FxDealAllocation>lambdaQuery()
                .eq(FxDealAllocation::getDealNo, dealNo)
                .orderByAsc(FxDealAllocation::getId));
    }

    /** 某业务单的分摊。 */
    default List<FxDealAllocation> findByRefNo(String refNo) {
        return selectList(Wrappers.<FxDealAllocation>lambdaQuery()
                .eq(FxDealAllocation::getRefNo, refNo));
    }

    /** 幂等键：成交号 + 业务类型 + 业务单号。 */
    default Optional<FxDealAllocation> findByDealAndRef(String dealNo, String refType, String refNo) {
        return Optional.ofNullable(selectOne(Wrappers.<FxDealAllocation>lambdaQuery()
                .eq(FxDealAllocation::getDealNo, dealNo)
                .eq(FxDealAllocation::getRefType, refType)
                .eq(FxDealAllocation::getRefNo, refNo)
                .last("LIMIT 1")));
    }
}
