package com.chaipay.channel.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 本地支付方式：PIX、SEPA 直接借记、UPI 收款、便利店现金这类「钱包之外」的方式。
 *
 * <p>跨境收单的转化率有一半靠这个：巴西没有卡的人用 PIX，德国人习惯 SEPA 扣款，
 * 日本人下班后去便利店付。只有卡和钱包，等于把这三块市场让出去。
 */
@TableName("apm_method")
@Getter
@Setter
@NoArgsConstructor
public class ApmMethod {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 方式编码，如 PIX / SEPA_DD / UPI / KONBINI。 */
    private String methodCode;

    /** 所属提供方编码。 */
    private String providerCode;

    /** 方式名称。 */
    private String methodName;

    /** 类型：WALLET / A2A / DIRECT_DEBIT / CASH / BNPL。 */
    private String methodType;

    /** 币种。 */
    private String currency;

    /** 状态：ACTIVE / DISABLED。 */
    private String status = "ACTIVE";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}