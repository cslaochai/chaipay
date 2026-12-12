package com.chaipay.agent.entity;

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
 * 分佣流水：一笔有效交易产生一条。
 *
 * <p>计佣基数是「商户实付 - 退款」后的金额，比例来自 agent_commission_rule。
 * 金额一律用最小单位（分）存，不用小数，避免跨币种汇总时出现舍入差。
 */
@TableName("agent_commission")
@Getter
@Setter
@NoArgsConstructor
public class AgentCommission {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 分佣号。 */
    @TableField("commission_no")
    private String commissionNo;

    /** 归属代理号。 */
    @TableField("agent_no")
    private String agentNo;

    /** 产生这笔分佣的商户号。 */
    @TableField("merchant_no")
    private String merchantNo;

    /** 业务日期，按自然日归集。 */
    @TableField("biz_date")
    private LocalDate bizDate;

    /** 计佣基数（分）。 */
    @TableField("base_minor")
    private long baseMinor;

    /** 分佣金额（分）。 */
    @TableField("commission_minor")
    private long commissionMinor;

    /** 币种，与商户结算币种一致。 */
    private String currency;

    /** 状态：待结算 / 已结算 / 已冲销。 */
    private Enums.AgentCommissionStatus status = Enums.AgentCommissionStatus.PENDING;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}
