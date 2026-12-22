package com.chaipay.open.wallet.trade.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.open.wallet.trade.entity.ChaipayNotifyTask;

import java.util.List;

/**
 * 商户通知任务仓储：轮询待投递任务、按状态统计，支撑失败重试。
 */
public interface ChaipayNotifyTaskRepository extends BaseRepository<ChaipayNotifyTask> {

    /** 某状态的任务，按下一次重试时间升序（到点的先发）。 */
    default List<ChaipayNotifyTask> findByStateOrderByNextRetryAtAsc(Enums.ChaipayNotifyStatus state) {
        return selectList(Wrappers.<ChaipayNotifyTask>lambdaQuery()
                .eq(ChaipayNotifyTask::getState, state)
                .orderByAsc(ChaipayNotifyTask::getNextRetryAt));
    }

    /** 后台列表：新任务在前。 */
    default List<ChaipayNotifyTask> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<ChaipayNotifyTask>lambdaQuery().orderByDesc(ChaipayNotifyTask::getId));
    }

    /**
     * 后台列表：按状态过滤并截断，排序规则与原页面一致。
     *
     * @param state 状态，null 则全部
     * @param limit 返回条数
     * @return 通知任务
     */
    default List<ChaipayNotifyTask> findRecent(Enums.ChaipayNotifyStatus state, int limit) {
        return selectList(Wrappers.<ChaipayNotifyTask>lambdaQuery()
                .eq(state != null, ChaipayNotifyTask::getState, state)
                .orderByAsc(state != null, ChaipayNotifyTask::getNextRetryAt)
                .orderByDesc(state == null, ChaipayNotifyTask::getId)
                .last("LIMIT " + limit));
    }

    /**
     * 后台列表分页：总数交给库统计，前端只取一页。
     *
     * @param state 状态，null 则全部
     * @param page  分页对象
     * @return 分页结果
     */
    default com.baomidou.mybatisplus.core.metadata.IPage<ChaipayNotifyTask> page(
            Enums.ChaipayNotifyStatus state,
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<ChaipayNotifyTask> page) {
        return selectPage(page, Wrappers.<ChaipayNotifyTask>lambdaQuery()
                .eq(state != null, ChaipayNotifyTask::getState, state)
                .orderByDesc(ChaipayNotifyTask::getId));
    }
}
