package com.chaipay.dispute.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 拒付流程阶段：Retrieval → Chargeback → Representment → Arbitration → Closed。
 *
 * <p>每一步都有截止日，过点就自动判负——卡组织不等人。
 * 单条 dispute 只有一个最终结果，但会留下多行阶段记录，这才是「流程」而不是「状态」。
 */
@TableName("chargeback_lifecycle")
@Getter
@Setter
@NoArgsConstructor
public class ChargebackLifecycle {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 流程号。 */
    private String lifecycleNo;

    /** 拒付单号。 */
    private String disputeNo;

    /** 阶段：RETRIEVAL / CHARGEBACK / REPRESENTMENT / ARBITRATION / CLOSED。 */
    private String stage;

    /** 本阶段截止时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deadline;

    /** 完成时间，未完成为空。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime completedAt;

    /** 备注。 */
    private String note;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}