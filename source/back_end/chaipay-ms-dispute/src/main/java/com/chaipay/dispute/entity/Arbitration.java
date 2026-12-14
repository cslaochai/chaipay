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
 * 仲裁（Arbitration）：再请款被驳回后，把案子交给卡组织裁决。
 *
 * <p>仲裁要收费，而且判负还要额外罚金，所以只对金额够大、证据够硬的案子提。
 * 结果三态：赢、输、各承担一半（SPLIT）。
 */
@TableName("arbitration")
@Getter
@Setter
@NoArgsConstructor
public class Arbitration {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 仲裁号。 */
    private String arbitrationNo;

    /** 拒付单号。 */
    private String disputeNo;

    /** 卡组织，如 VISA / MASTERCARD。 */
    private String scheme;

    /** 裁决结果：WON / LOST / SPLIT，未裁决为空。 */
    private String result;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime decidedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}