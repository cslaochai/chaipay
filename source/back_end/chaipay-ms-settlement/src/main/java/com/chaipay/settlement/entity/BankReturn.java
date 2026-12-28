package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 银行退票：出款被银行打回的凭证，支撑改账户后重出。 */
@TableName("bank_return")
@Getter
@Setter
@NoArgsConstructor
public class BankReturn {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 退票号。 */
    private String returnNo;

    /** 出款单号。 */
    private String payoutNo;

    /** 退回码。 */
    private String returnCode;

    /** 金额（分）。 */
    private long amountMinor;

    /** 退回原因。 */
    private String returnReason;

    /** 退回时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime returnedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
