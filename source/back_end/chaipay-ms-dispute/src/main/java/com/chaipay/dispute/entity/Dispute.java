package com.chaipay.dispute.entity;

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
 * 拒付（chargeback）。资金在开案时就先从商户待结算扣回，
 * 判赢才退回——这就是为什么新商户要有保证金/rolling reserve。
 */
@TableName("dispute")
@Getter
@Setter
@NoArgsConstructor
public class Dispute {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 拒付案件号，形如 DSP20261210103012345。 */
    @TableField("dispute_no")
    private String disputeNo;

    /** 关联的支付意图号，一笔交易原则上只开一个案件。 */
    private String intentNo;

    /** 被拒付的商户号，扣款对象。 */
    private String merchantNo;

    /** 拒付金额，交易币种最小单位。 */
    private long amountMinor;

    /** 交易币种。 */
    private String currency;

    /** 卡组织原因码：欺诈、未收到货、重复扣款等 */
    private String reasonCode;

    /** 案件状态：开案、已举证、判赢、判负、接受拒付。 */
    private Enums.DisputeStatus status;

    /** 举证截止日，过期视为接受拒付 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime evidenceDeadline;

    /** 开案时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime openedAt = LocalDateTime.now();

    /** 结案时间，未结案为空。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime resolvedAt;

    /** 举证说明/备注。 */
    private String note;
}
