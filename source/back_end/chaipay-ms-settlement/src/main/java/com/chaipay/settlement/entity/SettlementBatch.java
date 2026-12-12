package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 清算批次：按「渠道 + 结算币种 + 结算日」聚合，净额 = 总额 - 渠道费。
 */
@TableName("settlement_batch")
@Getter
@Setter
@NoArgsConstructor
public class SettlementBatch {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 批次号，按结算日 + 渠道 + 币种生成。 */
    @TableField("batch_no")
    private String batchNo;

    /** 渠道编码。 */
    private String channelCode;

    /** 渠道名称。 */
    private String channelName;

    /** 结算日。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate settleDate;

    /** 币种。 */
    private String currency;

    /** 批次交易总额。 */
    private long grossMinor;

    /** 渠道手续费，清算时直接从应收回款里扣 */
    private long channelCostMinor;

    /** 批次应结净额。 */
    private long netMinor;

    /** 明细笔数。 */
    private int itemCount;

    /** 批次状态。 */
    private Enums.SettlementStatus status = Enums.SettlementStatus.CREATED;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
