package com.chaipay.report.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 报表模板：报表中心的一个可选项，决定取哪张数据源、出哪些列。
 * 真实平台在这里挂 SQL 或指标口径，这里按分类走代码里的固定取数。
 */
@Entity
@Table(name = "report_template",
        uniqueConstraints = @UniqueConstraint(name = "uk_report_template_template_no", columnNames = "template_no"))
@Getter
@Setter
@NoArgsConstructor
public class ReportTemplate {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 模板号，前端按它发起生成。 */
    @Column(name = "template_no", nullable = false, length = 40)
    private String templateNo;

    /** 模板名称。 */
    @Column(name = "template_name", nullable = false, length = 80)
    private String templateName;

    /** 分类：TRADE / SETTLE / FEE / RISK / COMPLIANCE。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.ReportCategory category = Enums.ReportCategory.TRADE;

    /** 数据来源说明。 */
    @Column(name = "data_source", nullable = false, length = 120)
    private String dataSource;

    /** 状态：ENABLED / DISABLED。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.TemplateStatus status = Enums.TemplateStatus.ENABLED;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
