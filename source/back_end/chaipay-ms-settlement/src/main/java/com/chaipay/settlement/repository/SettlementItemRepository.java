package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.SettlementItem;

import java.util.List;

/**
 * 结算明细仓储：按批次查明细、按商户与币种汇总待结算金额。
 */
public interface SettlementItemRepository extends BaseRepository<SettlementItem> {

    /** 某批次下的全部明细。 */
    default List<SettlementItem> findByBatchNoOrderByIdAsc(String batchNo) {
        return selectList(Wrappers.<SettlementItem>lambdaQuery()
                .eq(SettlementItem::getBatchNo, batchNo)
                .orderByAsc(SettlementItem::getId));
    }
}
