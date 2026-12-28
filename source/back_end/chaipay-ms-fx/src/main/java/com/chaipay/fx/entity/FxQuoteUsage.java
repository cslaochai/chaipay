package com.chaipay.fx.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 报价使用记录：哪张锁汇报价被哪笔业务单用掉、用了多少。
 *
 * <p>「报价参与交易」的证据链起点：报价单本身只有价格，usage 才把它和具体交易绑定，
 * 让「任意一笔换汇交易可回溯报价、成交价、点差与对应分录」有据可查。
 */
@TableName("fx_quote_usage")
@Getter
@Setter
@NoArgsConstructor
public class FxQuoteUsage {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 使用号。 */
    @TableField("usage_no")
    private String usageNo;

    /** 报价号。 */
    @TableField("quote_no")
    private String quoteNo;

    /** 业务单号（支付意图号 / 出款单号）。 */
    @TableField("ref_no")
    private String refNo;

    /** 使用金额（分）。 */
    @TableField("used_amount_minor")
    private long usedAmountMinor;

    /** 使用时间。 */
    @TableField("used_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime usedAt;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
