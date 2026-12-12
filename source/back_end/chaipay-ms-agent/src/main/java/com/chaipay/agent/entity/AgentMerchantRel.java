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
 * 代理与商户的绑定关系：哪个代理发展的哪个商户。
 *
 * <p>一个商户同一时间只允许一条 ACTIVE 记录；换代理时旧记录置 RELEASED，再插一条新的，
 * 这样分佣能按绑定区间算，历史责任不会串。
 */
@TableName("agent_merchant_rel")
@Getter
@Setter
@NoArgsConstructor
public class AgentMerchantRel {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 代理号。 */
    @TableField("agent_no")
    private String agentNo;

    /** 商户号。 */
    @TableField("merchant_no")
    private String merchantNo;

    /** 绑定时间，分佣从这一天开始算。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("bind_at")
    private LocalDateTime bindAt;

    /** 绑定状态：合作中 / 已解除。 */
    private Enums.AgentMerchantRelStatus status = Enums.AgentMerchantRelStatus.ACTIVE;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}
