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
}
