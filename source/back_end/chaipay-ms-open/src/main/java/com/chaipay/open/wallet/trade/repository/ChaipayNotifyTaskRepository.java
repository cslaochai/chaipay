package com.chaipay.open.wallet.trade.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.open.wallet.trade.entity.ChaipayNotifyTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
/**
 * 商户通知任务仓储：轮询待投递任务、按状态统计，支撑失败重试。
 */

public interface ChaipayNotifyTaskRepository extends JpaRepository<ChaipayNotifyTask, Long> {

    List<ChaipayNotifyTask> findByStateOrderByNextRetryAtAsc(Enums.ChaipayNotifyStatus state);

    List<ChaipayNotifyTask> findAllByOrderByIdDesc();
}
