package com.chaipay.ledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 记账凭证：一笔业务在会计口径上的「一张纸」，借贷合计必须相等。
 *
 * <p>凭证与分录不是一回事：分录是账本的事实，凭证是会计期间的归档单位。
 * 期末结转、审计抽查、税务备查都按凭证走，所以凭证一旦记账就不再改，
 * 冲销走 REVERSED 状态 + 反向凭证。
 */
@TableName("voucher")
@Getter
@Setter
@NoArgsConstructor
public class Voucher {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 凭证号。 */
    private String voucherNo;

    /** 业务日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate voucherDate;

    /** 会计期间，如 2026-12。 */
    private String periodCode;

    /** 业务类型：CAPTURE / REFUND / CHARGEBACK / FX_CONVERSION / MERCHANT_PAYOUT / CHANNEL_SETTLEMENT / ADJUST。 */
    private String bizType;

    /** 来源业务单号。 */
    private String refNo;

    /** 凭证币种。 */
    private String currency;

    /** 借方合计（分）。 */
    private long totalDebitMinor;

    /** 贷方合计（分）。 */
    private long totalCreditMinor;

    /** 分录条数。 */
    private int entryCount;

    /** 状态：POSTED 已记账 / REVERSED 已冲销。 */
    private String status = "POSTED";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime postedAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}