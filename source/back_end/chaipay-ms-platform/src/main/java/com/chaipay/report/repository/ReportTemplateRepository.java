package com.chaipay.report.repository;

import com.chaipay.report.entity.ReportTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 报表模板仓储。
 */
public interface ReportTemplateRepository extends JpaRepository<ReportTemplate, Long> {

    Optional<ReportTemplate> findByTemplateNo(String templateNo);

    List<ReportTemplate> findAllByOrderByIdAsc();
}
