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
}
