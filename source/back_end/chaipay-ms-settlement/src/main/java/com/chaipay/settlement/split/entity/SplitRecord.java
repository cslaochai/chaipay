package com.chaipay.settlement.split.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 分账明细：一笔支付按规则拆出的每一份。 */
@TableName("split_record")
@Getter
@Setter
@NoArgsConstructor
public class SplitRecord {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 分账单号。 */
    private String splitNo;

    /** 支付单号。 */
    private String intentNo;

    /** 商户号。 */
    private String merchantNo;

    /** 规则号。 */
    private String ruleNo;

    /** 接收方编号。 */
    private String receiverNo;

    /** 接收方名称。 */
    private String receiverName;

    /** 接收方类型。 */
    private String receiverType;

    /** 分账金额（分）。 */
    private Long amountMinor;

    /** 币种。 */
    private String currency;

    /** CREATED / SETTLED。 */
    private String status = "CREATED";

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}