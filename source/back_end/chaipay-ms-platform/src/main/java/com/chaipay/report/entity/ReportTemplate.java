package com.chaipay.report.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 报表模板：报表中心的一个可选项，决定取哪张数据源、出哪些列。
 * 真实平台在这里挂 SQL 或指标口径，这里按分类走代码里的固定取数。
 */
@TableName("report_template")
@Getter
@Setter
@NoArgsConstructor
public class ReportTemplate {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 模板号，前端按它发起生成。 */
    private String templateNo;

    /** 模板名称。 */
    private String templateName;

    /** 分类：TRADE / SETTLE / FEE / RISK / COMPLIANCE。 */
    private Enums.ReportCategory category = Enums.ReportCategory.TRADE;

    /** 数据来源说明。 */
    private String dataSource;

    /** 状态：ENABLED / DISABLED。 */
    private Enums.TemplateStatus status = Enums.TemplateStatus.ENABLED;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
