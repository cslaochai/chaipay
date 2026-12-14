package com.chaipay.fee.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 逐笔费用明细：一行一个费用分项，交易/退款/拒付/出款/换汇都能挂。
 *
 * <p>这张表是「净额能不能还原」的关键：一笔 100 美元的收款，商户看到的是 93.42，
 * 中间那 6.58 由 interchange、assessment、markup、跨境费四段构成，不拆开就对不上账。
 */
@TableName("fee_detail")
@Getter
@Setter
@NoArgsConstructor
public class FeeDetail {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 费用流水号。 */
    private String feeNo;

    /** 业务类型：CAPTURE / REFUND / CHARGEBACK / PAYOUT / FX / ADJUST。 */
    private String bizType;

    /** 业务单号（尝试号、退款号、出款号等）。 */
    private String refNo;

    /** 支付意图号。 */
    private String intentNo;

    /** 商户号。 */
    private String merchantNo;

    /** 通道编码。 */
    private String channelCode;

    /** 费用类型。 */
    private String feeType;

    /** 承担方：MERCHANT / PLATFORM / CUSTOMER。 */
    private String payer;

    /** 计费基数（分）。 */
    private Long calcBaseMinor;

    /** 实际执行费率（万分比）。 */
    private Integer rateBps;

    /** 固定费（分）。 */
    private Long fixedFeeMinor;

    /** 费用金额（分，原币）。 */
    private long feeMinor;

    /** 费用币种。 */
    private String currency;

    /** 结算币种。 */
    private String settleCurrency;

    /** 折算汇率。 */
    private BigDecimal settleRate;

    /** 折结算币种后的费用（分）。 */
    private Long feeMinorSettle;

    /** 计费日期（日切）。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate chargeDate;

    /** 状态：ESTIMATED / CONFIRMED / REVERSED。 */
    private String status = "CONFIRMED";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}