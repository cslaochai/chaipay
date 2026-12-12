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
 * 汇兑损益：交割时按「中间价 vs 客户成交价」的差额确认，随凭证一起落库。
 *
 * <p>点差是平台做市的收入，但它不是凭空来的——客户价低于中间价的差额就是它。
 * 这笔损益必须和记账凭证同源，不能事后另算，否则账和报表对不上。
 */
@TableName("fx_gain_loss")
@Getter
@Setter
@NoArgsConstructor
public class FxGainLoss {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 损益号。 */
    @TableField("gl_no")
    private String glNo;

    /** 业务日期。 */
    @TableField("biz_date")
    private LocalDate bizDate;

    /** 损益币种，取买入币种（即平台收到的那一边）。 */
    private String currency;

    /** 收益，最小单位，恒为正。 */
    @TableField("gain_minor")
    private long gainMinor;

    /** 损失，最小单位，恒为正。 */
    @TableField("loss_minor")
    private long lossMinor;

    /** 净额，收益减损失，可负。 */
    @TableField("net_minor")
    private long netMinor;

    /** 对应记账批次号。 */
    @TableField("voucher_no")
    private String voucherNo;

    /** 创建时间。 */
    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}