package com.chaipay.settlement.split.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.split.entity.SplitSettlement;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** 分账结算单仓储。 */
public interface SplitSettlementRepository extends BaseRepository<SplitSettlement> {

    /** 按结算单号查。 */
    default Optional<SplitSettlement> findBySettleNo(String settleNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SplitSettlement>lambdaQuery()
                .eq(SplitSettlement::getSettleNo, settleNo)));
    }

    /** 接收方 + 结算日 + 币种唯一，用于重跑时复用原单。 */
    default Optional<SplitSettlement> findKey(String receiverNo, LocalDate date, String currency) {
        return Optional.ofNullable(selectOne(Wrappers.<SplitSettlement>lambdaQuery()
                .eq(SplitSettlement::getReceiverNo, receiverNo)
                .eq(SplitSettlement::getSettleDate, date)
                .eq(SplitSettlement::getCurrency, currency)));
    }

    /** 列表，可按状态过滤。 */
    default List<SplitSettlement> listRecent(String status, int limit) {
        var q = Wrappers.<SplitSettlement>lambdaQuery();
        if (status != null && !status.isBlank()) {
            q.eq(SplitSettlement::getStatus, status);
        }
        return selectList(q.orderByDesc(SplitSettlement::getId).last("LIMIT " + limit));
    }
}