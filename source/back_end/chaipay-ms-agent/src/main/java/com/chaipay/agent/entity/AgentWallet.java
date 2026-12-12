package com.chaipay.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 代理钱包：分佣先进钱包，攒够起结金额再结算打款。
 *
 * <p>可用余额 = 余额 - 冻结。冻结通常是已算出结算单但还没打款的那部分，
 * 打款成功后从冻结里扣掉，不会出现两边同时能动的钱。
 */
@TableName("agent_wallet")
@Getter
@Setter
@NoArgsConstructor
public class AgentWallet {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 代理号，一个代理一个钱包。 */
    @TableField("agent_no")
    private String agentNo;

    /** 余额（分），含冻结部分。 */
    @TableField("balance_minor")
    private long balanceMinor;

    /** 冻结金额（分）：已进结算单、尚未打款。 */
    @TableField("frozen_minor")
    private long frozenMinor;

    /** 可用金额（分）：可以发起提现的部分。 */
    @TableField("available_minor")
    private long availableMinor;

    /** 最后变动时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}
