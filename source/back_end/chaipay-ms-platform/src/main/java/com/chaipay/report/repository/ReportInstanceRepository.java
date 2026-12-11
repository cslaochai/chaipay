package com.chaipay.report.repository;

import com.chaipay.report.entity.ReportInstance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 报表实例仓储：下载中心按生成时间倒序列出。
 */
public interface ReportInstanceRepository extends JpaRepository<ReportInstance, Long> {

    Optional<ReportInstance> findByInstanceNo(String instanceNo);

    List<ReportInstance> findAllByOrderByIdDesc();
}
