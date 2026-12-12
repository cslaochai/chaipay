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
 * 代理结算单：按周期把钱包里的分佣结算给代理。
 *
 * <p>一张单覆盖一个自然区间，金额是区间内 PENDING 分佣之和；
 * 打款成功把分佣置 SETTLED 并解冻钱包，打款失败则把冻结原样退回。
 */
@TableName("agent_settle")
@Getter
@Setter
@NoArgsConstructor
public class AgentSettle {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 结算号。 */
    @TableField("settle_no")
    private String settleNo;

    /** 代理号。 */
    @TableField("agent_no")
    private String agentNo;

    /** 结算周期起。 */
    @TableField("period_start")
    private LocalDate periodStart;

    /** 结算周期止。 */
    @TableField("period_end")
    private LocalDate periodEnd;

    /** 结算金额（分）。 */
    @TableField("amount_minor")
    private long amountMinor;

    /** 状态：已算出 / 已打款 / 打款失败。 */
    private Enums.AgentSettleStatus status = Enums.AgentSettleStatus.CALCULATED;

    /** 打款时间，未打款为空。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("paid_at")
    private LocalDateTime paidAt;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}
