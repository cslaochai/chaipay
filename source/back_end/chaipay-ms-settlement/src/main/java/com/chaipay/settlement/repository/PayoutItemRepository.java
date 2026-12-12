package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.PayoutItem;

import java.util.List;

/**
 * 打款明细仓储：按打款单查本次覆盖的结算单，成功时逐条核销。
 */
public interface PayoutItemRepository extends BaseRepository<PayoutItem> {

    /** 某张打款单覆盖的明细分录。 */
    default List<PayoutItem> findByPayoutNoOrderByIdAsc(String payoutNo) {
        return selectList(Wrappers.<PayoutItem>lambdaQuery()
                .eq(PayoutItem::getPayoutNo, payoutNo)
                .orderByAsc(PayoutItem::getId));
    }

    /** 反查：某个来源单据（如结算批次）被哪张打款单覆盖（链路追踪用）。 */
    default List<PayoutItem> findBySourceTypeAndSourceNoOrderByIdAsc(String sourceType, String sourceNo) {
        return selectList(Wrappers.<PayoutItem>lambdaQuery()
                .eq(PayoutItem::getSourceType, sourceType)
                .eq(PayoutItem::getSourceNo, sourceNo)
                .orderByAsc(PayoutItem::getId));
    }
}
