package com.chaipay.fx.entity;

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
 * 涉外收付申报：跨境收款的合规凭据，逐笔对应一笔交易或出款。
 *
 * <p>监管只认「这笔钱从哪来、为什么来、付给谁」，所以每笔单都要落到国际收支交易编码上。
 * 平台代商户做间接申报（AGENT），商户不必自己去银行填单，这也是持牌机构的价值所在。
 */
@TableName("declaration")
@Getter
@Setter
@NoArgsConstructor
public class Declaration {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 申报号，形如 DEC20261212103012345。 */
    @TableField("declaration_no")
    private String declarationNo;

    /** 收付类型：COLLECTION 涉外收款 / PAYMENT 涉外付款。 */
    @TableField("biz_type")
    private Enums.DeclarationBizType bizType;

    /** 关联类型：TRADE 交易 / PAYOUT 出款 / REFUND 退款。 */
    @TableField("ref_type")
    private Enums.DeclarationRefType refType;

    /** 关联单号。 */
    @TableField("ref_no")
    private String refNo;

    /** 商户号。 */
    @TableField("merchant_no")
    private String merchantNo;

    /** 金额，最小单位。 */
    @TableField("amount_minor")
    private long amountMinor;

    /** 币种。 */
    private String currency;

    /** 折美元金额，监管按美元口径统计。 */
    @TableField("amount_usd_minor")
    private long amountUsdMinor;

    /** 国际收支交易编码，货物贸易出口收汇默认 121010。 */
    @TableField("trade_code")
    private String tradeCode;

    /** 付款人。 */
    @TableField("payer_name")
    private String payerName;

    /** 收款人。 */
    @TableField("payee_name")
    private String payeeName;

    /** 对方国家/地区，ISO-3166 alpha-2。 */
    @TableField("country_code")
    private String countryCode;

    /** 申报方式：SELF 直接申报 / AGENT 间接申报。 */
    @TableField("declare_type")
    private String declareType;

    /** 状态：PENDING 待报送 / SUBMITTED 已报送 / ACCEPTED 已受理 / REJECTED / CORRECTED。 */
    private Enums.DeclarationStatus status = Enums.DeclarationStatus.PENDING;

    /** 银行或数字外管回执号。 */
    @TableField("bank_ref")
    private String bankRef;

    /** 报送时间。 */
    @TableField("submitted_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submittedAt;

    /** 受理时间。 */
    @TableField("accepted_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime acceptedAt;

    /** 创建时间。 */
    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}