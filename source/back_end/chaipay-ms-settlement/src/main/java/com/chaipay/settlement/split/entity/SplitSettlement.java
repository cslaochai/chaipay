package com.chaipay.settlement.split.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 分账结算单：接收方某天的钱汇总成一张，打款后置 PAID。 */
@TableName("split_settlement")
@Getter
@Setter
@NoArgsConstructor
public class SplitSettlement {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 结算单号。 */
    private String settleNo;

    /** 接收方编号。 */
    private String receiverNo;

    /** 接收方名称。 */
    private String receiverName;

    /** 接收方类型。 */
    private String receiverType;

    /** 结算日。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate settleDate;

    /** 结算金额（分）。 */
    private Long amountMinor;

    /** 币种。 */
    private String currency;

    /** 汇总的业务笔数。 */
    private Integer recordCount = 0;

    /** PENDING / PAID。 */
    private String status = "PENDING";

    /** 打款时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime paidAt;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}