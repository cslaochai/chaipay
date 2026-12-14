package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.ReconTask;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 对账任务仓储：按日期与状态查执行留痕。
 */
public interface ReconTaskRepository extends BaseRepository<ReconTask> {

    /** 按任务号取。 */
    default Optional<ReconTask> findByTaskNo(String taskNo) {
        return Optional.ofNullable(selectOne(Wrappers.<ReconTask>lambdaQuery()
                .eq(ReconTask::getTaskNo, taskNo)));
    }

    /** 最近任务，新任务在前。 */
    default List<ReconTask> findRecent(int limit) {
        return selectList(Wrappers.<ReconTask>lambdaQuery()
                .orderByDesc(ReconTask::getId)
                .last("LIMIT " + limit));
    }

    /** 某天的任务。 */
    default List<ReconTask> findByBizDate(LocalDate bizDate) {
        return selectList(Wrappers.<ReconTask>lambdaQuery()
                .eq(ReconTask::getBizDate, bizDate)
                .orderByDesc(ReconTask::getId));
    }
}