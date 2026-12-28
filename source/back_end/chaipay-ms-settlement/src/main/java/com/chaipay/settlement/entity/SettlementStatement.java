package com.chaipay.settlement.entity;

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
 * 结算单：批次 × 商户的一份「冻结」口径。
 *
 * <p>原来结算单是运行时按 SQL 分组算出来的，历史口径会随明细变化而变；
 * 落表后同一结算单的周期、净额、费率口径固定下来，商户拿到的账单可复核、可举证。
 */
@TableName("settlement_statement")
@Getter
@Setter
@NoArgsConstructor
public class SettlementStatement {

    /** 状态：已生成、已复核确认。 */
    public static final String GENERATED = "GENERATED";
    public static final String CONFIRMED = "CONFIRMED";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 结算单号。 */
    private String statementNo;

    /** 商户号。 */
    private String merchantNo;

    /** 周期起。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodStart;

    /** 周期止。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodEnd;

    /** 币种。 */
    private String currency;

    /** 净额（分），生成时冻结，不再随明细变动。 */
    private long netMinor;

    /** 状态：GENERATED / CONFIRMED。 */
    private String status = GENERATED;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
