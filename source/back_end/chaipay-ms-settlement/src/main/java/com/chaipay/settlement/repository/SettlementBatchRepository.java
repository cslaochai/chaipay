package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.SettlementBatch;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 清算批次仓储：按结算日与渠道查批次，倒序列出。
 */
public interface SettlementBatchRepository extends BaseRepository<SettlementBatch> {

    /** 按批次号查询。 */
    default Optional<SettlementBatch> findByBatchNo(String batchNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SettlementBatch>lambdaQuery()
                .eq(SettlementBatch::getBatchNo, batchNo)));
    }

    /** 后台列表：新批次在前。 */
    default List<SettlementBatch> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<SettlementBatch>lambdaQuery().orderByDesc(SettlementBatch::getId));
    }

    /** 某结算日的全部批次。 */
    default List<SettlementBatch> findBySettleDateOrderByIdDesc(LocalDate settleDate) {
        return selectList(Wrappers.<SettlementBatch>lambdaQuery()
                .eq(SettlementBatch::getSettleDate, settleDate)
                .orderByDesc(SettlementBatch::getId));
    }

    /** 报表导出：按结算日窗口取批次，时间条件与条数在库内收敛。 */
    default List<SettlementBatch> findBySettleDateBetween(LocalDate from, LocalDate to, int limit) {
        return selectList(Wrappers.<SettlementBatch>lambdaQuery()
                .ge(SettlementBatch::getSettleDate, from)
                .le(SettlementBatch::getSettleDate, to)
                .orderByDesc(SettlementBatch::getId)
                .last("LIMIT " + limit));
    }

    /** 在途批次：未到 PAID 的都算在途，后台任务按状态推进。 */
    default List<SettlementBatch> findInFlight(int limit) {
        return selectList(Wrappers.<SettlementBatch>lambdaQuery()
                .in(SettlementBatch::getStatus, "CREATED", "CONFIRMED", "BANK_CREDITED")
                .orderByAsc(SettlementBatch::getId)
                .last("LIMIT " + limit));
    }
}
