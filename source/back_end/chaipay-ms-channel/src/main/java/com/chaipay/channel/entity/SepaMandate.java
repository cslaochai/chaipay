package com.chaipay.channel.entity;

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
 * SEPA 授权（Mandate）：欧洲直接借记的「一纸授权书」，没有它就不能从客户账户扣钱。
 *
 * <p>IBAN 只存脱敏形式。授权号 + 债权人标识（UMR）是发起扣款的必备要素，
 * 缺一个银行就退单，退单费用还得我们承担。
 */
@TableName("sepa_mandate")
@Getter
@Setter
@NoArgsConstructor
public class SepaMandate {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 授权号。 */
    private String mandateNo;

    /** 商户号。 */
    private String merchantNo;

    /** 付款人 IBAN（脱敏，只留前后各四位）。 */
    private String debtorIbanMasked;

    /** 债权人标识（UMR）。 */
    private String umr;

    /** 签署日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate signedAt;

    /** 状态：ACTIVE / CANCELLED / EXPIRED。 */
    private String status = "ACTIVE";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}