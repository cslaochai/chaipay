package com.chaipay.ledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 账本分录，只追加不修改。退货/拒付一律用反向分录，不做「改原记录」。
 * 余额永远由分录汇总得出，避免出现「余额字段和明细对不上」的经典事故。
 */
@TableName("ledger_entry")
@Getter
@Setter
@NoArgsConstructor
public class LedgerEntry {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 分录号，单条分录的唯一标识。 */
    private String entryNo;

    /** 记账批次号：同一笔业务的借贷分录共享一个 txnId。 */
    private String txnId;

    /** 科目编码。 */
    private String accountNo;

    /** 借贷方向。 */
    private Enums.Direction direction;

    /** 金额，恒为正，方向由 direction 表达。 */
    private Long amountMinor;

    /** 币种。 */
    private String currency;

    /** 业务类型：请款、退款、清算、出款、拒付、换汇等。 */
    private Enums.LedgerBizType bizType;

    /** 关联业务单号：intentNo / refundNo / batchNo */
    private String refNo;

    /** 记账时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}