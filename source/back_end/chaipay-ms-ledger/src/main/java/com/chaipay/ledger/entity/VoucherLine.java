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
 * 凭证分录行：凭证上的第 N 行，一借一贷各自成行。
 */
@TableName("voucher_line")
@Getter
@Setter
@NoArgsConstructor
public class VoucherLine {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属凭证号。 */
    private String voucherNo;

    /** 行号，从 1 开始。 */
    private int lineNo;

    /** 科目账号。 */
    private String accountNo;

    /** 借贷方向。 */
    private Enums.Direction direction;

    /** 金额（分）。 */
    private long amountMinor;

    /** 币种。 */
    private String currency;

    /** 摘要，说明这一行记的是什么。 */
    private String summary;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}