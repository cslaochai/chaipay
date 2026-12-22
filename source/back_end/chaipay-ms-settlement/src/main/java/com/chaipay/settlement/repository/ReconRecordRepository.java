package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.ReconRecord;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 对账记录仓储：按日期与结果查询，差错单单独筛出待处理。
 */
public interface ReconRecordRepository extends BaseRepository<ReconRecord> {

    /** 某对账日的全部记录。 */
    default List<ReconRecord> findByReconDateOrderByIdAsc(LocalDate reconDate) {
        return selectList(Wrappers.<ReconRecord>lambdaQuery()
                .eq(ReconRecord::getReconDate, reconDate)
                .orderByAsc(ReconRecord::getId));
    }

    /** 后台列表：新记录在前。 */
    default List<ReconRecord> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<ReconRecord>lambdaQuery().orderByDesc(ReconRecord::getId));
    }

    /** 按结果状态筛选。 */
    default List<ReconRecord> findByStatusOrderByIdDesc(Enums.ReconStatus status) {
        return selectList(Wrappers.<ReconRecord>lambdaQuery()
                .eq(ReconRecord::getStatus, status)
                .orderByDesc(ReconRecord::getId));
    }

    /** 按对账号查询。 */
    default Optional<ReconRecord> findByReconId(String reconId) {
        return Optional.ofNullable(selectOne(Wrappers.<ReconRecord>lambdaQuery()
                .eq(ReconRecord::getReconId, reconId)));
    }

    /** 不在指定结果内的记录数，即差错与待处理的总量。 */
    default long countByStatusNotIn(List<Enums.ReconStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return count();
        }
        Long total = selectCount(Wrappers.<ReconRecord>lambdaQuery()
                .notIn(ReconRecord::getStatus, statuses));
        return total == null ? 0L : total;
    }

    /** 重跑某日对账前先清空当天记录。 */
    default void deleteByReconDate(LocalDate reconDate) {
        delete(Wrappers.<ReconRecord>lambdaQuery().eq(ReconRecord::getReconDate, reconDate));
    }

    /**
     * 对账记录分页：日期、结果、关键字下推到库，10 万行也只取一页。
     *
     * @param date     对账日，可空
     * @param status   结果，可空
     * @param keyword  对账号/渠道流水号/支付单号，可空
     * @param page     分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<ReconRecord> page(
            LocalDate date, Enums.ReconStatus status, String keyword,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<ReconRecord> page) {
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        String kw = hasKeyword ? keyword.trim() : null;
        return selectPage(page, Wrappers.<ReconRecord>lambdaQuery()
                .eq(date != null, ReconRecord::getReconDate, date)
                .eq(status != null, ReconRecord::getStatus, status)
                .and(hasKeyword, w -> w.like(ReconRecord::getReconId, kw)
                        .or().like(ReconRecord::getChannelRef, kw)
                        .or().like(ReconRecord::getIntentNo, kw)
                        .or().like(ReconRecord::getChannelCode, kw))
                .orderByDesc(ReconRecord::getId));
    }

    /**
     * 差错单分页：只取未处理且非一致的记录，条件与总数交给库。
     *
     * @param keyword 交易单号/对账号，可空
     * @param page    分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<ReconRecord> pageExceptions(
            String keyword, com.baomidou.mybatisplus.extension.plugins.pagination.Page<ReconRecord> page) {
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        String kw = hasKeyword ? keyword.trim() : null;
        return selectPage(page, Wrappers.<ReconRecord>lambdaQuery()
                .notIn(ReconRecord::getStatus, Enums.ReconStatus.MATCHED, Enums.ReconStatus.RESOLVED)
                .and(hasKeyword, w -> w.like(ReconRecord::getIntentNo, kw)
                        .or().like(ReconRecord::getReconId, kw)
                        .or().like(ReconRecord::getChannelRef, kw))
                .orderByDesc(ReconRecord::getId));
    }
}
