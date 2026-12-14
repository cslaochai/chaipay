package com.chaipay.settlement.subscription.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 订阅套餐：商户定义"多久扣多少钱"。 */
@TableName("sub_plan")
@Getter
@Setter
@NoArgsConstructor
public class SubPlan {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 套餐号。 */
    private String planNo;

    /** 商户号。 */
    private String merchantNo;

    /** 套餐名称。 */
    private String planName;

    /** 每期金额（分）。 */
    private Long amountMinor;

    /** 币种。 */
    private String currency = "CNY";

    /** 周期单位：DAY / MONTH。 */
    private String periodUnit = "MONTH";

    /** 周期数。 */
    private Integer periodCount = 1;

    /** 试用天数，0 表示签约即扣。 */
    private Integer trialDays = 0;

    /** ACTIVE / CLOSED。 */
    private String status = "ACTIVE";

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}