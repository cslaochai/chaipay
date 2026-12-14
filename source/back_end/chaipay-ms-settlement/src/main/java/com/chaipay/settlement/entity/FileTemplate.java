package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 对账文件模板：渠道给的对账单长什么样，决定解析器怎么读。
 *
 * <p>把分隔符、编码、表头行数做成配置而不是写死在代码里，换一家渠道只加一条模板，
 * 不改代码、不发版。
 */
@TableName("file_template")
@Getter
@Setter
@NoArgsConstructor
public class FileTemplate {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 模板号。 */
    private String templateNo;

    /** 模板名称。 */
    private String templateName;

    /** 文件类型，如 CSV / TXT / XLSX。 */
    private String fileType;

    /** 分隔符。 */
    private String delimiter;

    /** 编码，如 UTF-8 / GBK。 */
    private String encoding;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}