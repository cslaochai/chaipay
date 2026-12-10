package com.chaipay.open.repository;

import com.chaipay.open.entity.ChaipayNotifyTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
/**
 * 商户通知任务仓储：轮询待投递任务、按状态统计，支撑失败重试。
 */

public interface ChaipayNotifyTaskRepository extends JpaRepository<ChaipayNotifyTask, Long> {

    List<ChaipayNotifyTask> findByStateOrderByNextRetryAtAsc(String state);

    List<ChaipayNotifyTask> findAllByOrderByIdDesc();
}
