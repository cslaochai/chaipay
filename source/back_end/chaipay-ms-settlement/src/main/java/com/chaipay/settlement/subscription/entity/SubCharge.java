package com.chaipay.settlement.subscription.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 订阅扣款单：一期一条，失败重试会追加新单，attempt_no 递增。 */
@TableName("sub_charge")
@Getter
@Setter
@NoArgsConstructor
public class SubCharge {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 扣款单号。 */
    private String chargeNo;

    /** 授权号。 */
    private String mandateNo;

    /** 套餐号。 */
    private String planNo;

    /** 商户号。 */
    private String merchantNo;

    /** 扣款金额（分）。 */
    private Long amountMinor;

    /** 币种。 */
    private String currency;

    /** 本期第几次尝试。 */
    private Integer attemptNo = 1;

    /** SUCCESS / FAILED。 */
    private String status = "SUCCESS";

    /** 支付流水号。 */
    private String paymentRef;

    /** 失败原因。 */
    private String failReason;

    /** 扣款时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime billedAt = LocalDateTime.now();
}