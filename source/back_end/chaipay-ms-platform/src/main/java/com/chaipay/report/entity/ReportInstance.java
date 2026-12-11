package com.chaipay.report.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 报表实例：每次「生成」落一行，文件生成完就能在下载中心取。
 * 生成是同步的，量上来以后把 generate 换成异步任务即可，实例表不用改。
 */
@Entity
@Table(name = "report_instance",
        uniqueConstraints = @UniqueConstraint(name = "uk_report_instance_instance_no", columnNames = "instance_no"),
        indexes = @Index(name = "idx_report_instance_template_no", columnList = "template_no"))
@Getter
@Setter
@NoArgsConstructor
public class ReportInstance {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 实例号，同时是下载文件名的前缀。 */
    @Column(name = "instance_no", nullable = false, length = 40)
    private String instanceNo;

    /** 模板号。 */
    @Column(name = "template_no", nullable = false, length = 40)
    private String templateNo;

    /** 生成参数，如日期区间。 */
    @Column(length = 500)
    private String params;

    /** 文件名，落盘在 data/reports 下；失败时为空。 */
    @Column(name = "file_url", length = 400)
    private String fileUrl;

    /** 状态：GENERATING / READY / FAILED。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.ReportInstanceStatus status = Enums.ReportInstanceStatus.GENERATING;

    @Column(name = "generated_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime generatedAt;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
