package com.chaipay.fx.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 外汇头寸：按币种记录当日的多头与空头，净头寸即敞口。
 *
 * <p>平台每结一笔汇，就少一份外币、多一份本币。头寸表是「敞口从哪来」的唯一账本，
 * 净头寸超过限额时应当对冲，链路上就能看到对冲单。
 */
@TableName("fx_position")
@Getter
@Setter
@NoArgsConstructor
public class FxPosition {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 头寸号，币种 + 日期唯一。 */
    @TableField("position_no")
    private String positionNo;

    /** 币种。 */
    private String currency;

    /** 头寸日期。 */
    @TableField("position_date")
    private LocalDate positionDate;

    /** 多头：买入累计。 */
    @TableField("long_minor")
    private long longMinor;

    /** 空头：卖出累计。 */
    @TableField("short_minor")
    private long shortMinor;

    /** 净头寸：多头减空头，可负。 */
    @TableField("net_minor")
    private long netMinor;

    /** 创建时间。 */
    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}