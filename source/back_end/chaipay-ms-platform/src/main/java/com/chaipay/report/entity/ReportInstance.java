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
 * 报表实例：每次「生成」落一行，文件生成完就能在下载中心取。
 * 生成是同步的，量上来以后把 generate 换成异步任务即可，实例表不用改。
 */
@TableName("report_instance")
@Getter
@Setter
@NoArgsConstructor
public class ReportInstance {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 实例号，同时是下载文件名的前缀。 */
    private String instanceNo;

    /** 模板号。 */
    private String templateNo;

    /** 生成参数，如日期区间。 */
    private String params;

    /** 文件名，落盘在 data/reports 下；失败时为空。 */
    private String fileUrl;

    /** 状态：GENERATING / READY / FAILED。 */
    private Enums.ReportInstanceStatus status = Enums.ReportInstanceStatus.GENERATING;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime generatedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
