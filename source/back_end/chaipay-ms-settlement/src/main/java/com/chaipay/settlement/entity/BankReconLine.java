package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 银行对账文件明细：银行文件里的一笔 DTL。
 *
 * <p>只做落库与勾对标记，不做业务改写；金额全部按分存，展示时再转元。
 */
@TableName("bank_recon_line")
@Getter
@Setter
@NoArgsConstructor
public class BankReconLine {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 银行文件号。 */
    private String fileNo;

    /** 文件内序号。 */
    private Integer seq;

    /** 银行流水号。 */
    private String txnNo;

    /** 发生时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime occurredAt;

    /** 银行账号。 */
    private String accountNo;

    /** C 收 / D 支。 */
    private String direction;

    /** 金额（分）。 */
    private Long amountMinor = 0L;

    /** 币种。 */
    private String currency;

    /** 银行业务类型。 */
    private String bizType;

    /** 银行回传的业务单号，勾对主键。 */
    private String refNo;

    /** 对方账号。 */
    private String counterpartyAccount;

    /** 记账后余额（分）。 */
    private Long balanceAfterMinor;

    /** MATCHED / AMOUNT_DIFF / BANK_ONLY / IGNORED。 */
    private String matchStatus = "UNMATCHED";

    /** 匹配到的平台单号。 */
    private String internalRef;
}