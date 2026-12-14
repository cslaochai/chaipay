package com.chaipay.merchant.compliance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 名单筛查记录：制裁、PEP、负面新闻三类名单各留一条。 */
@TableName("aml_screening")
@Getter
@Setter
@NoArgsConstructor
public class AmlScreening {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 筛查单号。 */
    private String screenNo;

    /** MERCHANT / CUSTOMER。 */
    private String subjectType;

    /** 主体编号。 */
    private String subjectRef;

    /** 主体名称。 */
    private String subjectName;

    /** SANCTION / PEP / ADVERSE。 */
    private String listType;

    /** 是否命中。 */
    private Integer matched = 0;

    /** 相似度 0-100。 */
    private Integer matchScore = 0;

    /** 命中名单名称。 */
    private String listName;

    /** CLEAR / HIT。 */
    private String status = "CLEAR";

    /** 筛查时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}