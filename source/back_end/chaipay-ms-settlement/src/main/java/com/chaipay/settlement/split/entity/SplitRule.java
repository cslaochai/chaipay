package com.chaipay.settlement.split.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 分账规则：一个商户一套在用规则，决定按什么基数拆。 */
@TableName("split_rule")
@Getter
@Setter
@NoArgsConstructor
public class SplitRule {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 规则号。 */
    private String ruleNo;

    /** 商户号。 */
    private String merchantNo;

    /** 规则名称。 */
    private String ruleName;

    /** 基数：GROSS=订单金额 / NET=扣费后金额。 */
    private String basis = "GROSS";

    /** ACTIVE / CLOSED。 */
    private String status = "ACTIVE";

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}