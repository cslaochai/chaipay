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

import java.time.LocalDateTime;

/**
 * 代理钱包动账流水：每笔变动都带变动后余额快照。
 *
 * <p>带快照是为了能对账——把任意时点的流水余额和钱包余额比一遍，
 * 差一分就说明中间有笔账没记上。
 */
@TableName("agent_wallet_txn")
@Getter
@Setter
@NoArgsConstructor
public class AgentWalletTxn {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 流水号。 */
    @TableField("txn_no")
    private String txnNo;

    /** 代理号。 */
    @TableField("agent_no")
    private String agentNo;

    /** 动账类型：分佣入账 / 提现出账 / 人工调账。 */
    @TableField("biz_type")
    private Enums.AgentWalletBizType bizType;

    /** 金额（分），正数入账、负数出账。 */
    @TableField("amount_minor")
    private long amountMinor;

    /** 变动后余额（分）。 */
    @TableField("balance_minor")
    private long balanceMinor;

    /** 关联单号：分佣号、结算号或提现单号。 */
    @TableField("ref_no")
    private String refNo;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}
