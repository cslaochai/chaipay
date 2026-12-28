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

/** 成交分摊：一笔换汇成交对应到哪笔业务单、分摊了多少，串起成交与凭证。 */
@TableName("fx_deal_allocation")
@Getter
@Setter
@NoArgsConstructor
public class FxDealAllocation {

    /** 业务类型：TRADE 交易 / PAYOUT 出款。 */
    public static final String TRADE = "TRADE";
    public static final String PAYOUT = "PAYOUT";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("alloc_no")
    private String allocNo;

    @TableField("deal_no")
    private String dealNo;

    @TableField("ref_type")
    private String refType;

    @TableField("ref_no")
    private String refNo;

    @TableField("amount_minor")
    private long amountMinor;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
