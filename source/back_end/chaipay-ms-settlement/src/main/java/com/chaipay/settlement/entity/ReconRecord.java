package com.chaipay.settlement.entity;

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
 * 一条对账结果。差错不「调平」，只标记状态并挂账等人工处理——
 * 直接把差异抹掉是最典型的掩盖事故。
 */
@TableName("recon_record")
@Getter
@Setter
@NoArgsConstructor
public class ReconRecord {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 对账号。 */
    @TableField("recon_id")
    private String reconId;

    /** 对账日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate reconDate;

    /** 渠道编码。 */
    private String channelCode;

    /** 币种。 */
    private String currency;

    /** 渠道侧参考号。 */
    private String channelRef;

    /** 本地支付单号。 */
    private String intentNo;

    /** 本地渠道尝试号。 */
    private String attemptNo;

    /** 本地金额。 */
    private long internalAmountMinor;

    /** 渠道金额。 */
    private long channelAmountMinor;

    /** 本地手续费。 */
    private long internalFeeMinor;

    /** 渠道手续费。 */
    private long channelFeeMinor;

    /** 差异金额，非 0 即为差错。 */
    private long diffMinor;

    /** 对账结果：平账 / 长款 / 短款 / 待处理。 */
    private Enums.ReconStatus status;

    /** 备注。 */
    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 差错处理时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime resolvedAt;
}
