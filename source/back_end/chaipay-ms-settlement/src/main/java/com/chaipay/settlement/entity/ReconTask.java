package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 对账任务：一次对账批的执行留痕，记录谁在什么时候跑、跑成没跑成。
 *
 * <p>差错能不能复盘，取决于有没有这条任务记录：只留差错明细、不留批次，
 * 事后没法回答「那天到底跑没跑、跑了几次」。
 */
@TableName("recon_task")
@Getter
@Setter
@NoArgsConstructor
public class ReconTask {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 任务号。 */
    private String taskNo;

    /** 对账日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate bizDate;

    /** 范围：CHANNEL / BANK / MERCHANT / ALL。 */
    private String scope;

    /** 范围取值，ALL 时为 *。 */
    private String scopeRef;

    /** 状态：PENDING / RUNNING / SUCCESS / FAILED。 */
    private String status = "PENDING";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}