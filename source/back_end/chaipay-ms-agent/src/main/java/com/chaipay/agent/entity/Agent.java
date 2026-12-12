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
 * 代理商主体：自然人代理或公司代理。
 *
 * <p>代理号是这一域的根，账号、名下商户、分佣流水、钱包、结算单全部挂在 agentNo 上。
 * 层级字段决定分佣是只结算给自己，还是要向上级分出一部分。
 */
@TableName("agent")
@Getter
@Setter
@NoArgsConstructor
public class Agent {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 代理号，对外唯一标识。 */
    @TableField("agent_no")
    private String agentNo;

    /** 代理名称，公司主体填公司名，自然人填姓名。 */
    @TableField("agent_name")
    private String agentName;

    /** 主体类型：自然人 / 公司，进件材料按它区分。 */
    @TableField("agent_type")
    private Enums.AgentType agentType;

    /** 上级代理号，一级代理为空。 */
    @TableField("parent_no")
    private String parentNo;

    /** 代理层级，1 为直签一级。 */
    @TableField("level_no")
    private int levelNo;

    /** 状态：正常 / 冻结 / 解约。冻结期间新交易不再计佣。 */
    private Enums.AgentStatus status = Enums.AgentStatus.ACTIVE;

    /** 签约时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}
