package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.SettlementPayout;

import java.util.List;
import java.util.Optional;

/**
 * 打款单仓储：按打款单号查单，分页列出并统计在途金额。
 */
public interface SettlementPayoutRepository extends BaseRepository<SettlementPayout> {

    /** 按打款单号查询。 */
    default Optional<SettlementPayout> findByPayoutNo(String payoutNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SettlementPayout>lambdaQuery()
                .eq(SettlementPayout::getPayoutNo, payoutNo)));
    }

    /** 后台列表：新打款单在前。 */
    default List<SettlementPayout> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<SettlementPayout>lambdaQuery()
                .orderByDesc(SettlementPayout::getId));
    }

    /** 按状态筛选，主键升序。 */
    default List<SettlementPayout> findByStatusOrderByIdAsc(String status) {
        return selectList(Wrappers.<SettlementPayout>lambdaQuery()
                .eq(SettlementPayout::getStatus, status)
                .orderByAsc(SettlementPayout::getId));
    }
}
