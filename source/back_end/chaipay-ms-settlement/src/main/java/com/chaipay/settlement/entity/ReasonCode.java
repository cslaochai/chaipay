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
 * 差错码字典：把各家渠道 / 卡组织的原始码翻译成平台统一口径。
 *
 * <p>同一条「余额不足」，卡组织说 51、银行说 R01、钱包说 INSUFFICIENT_FUNDS，
 * 平台只认一个平台码，前端与对账口径才不会被渠道牵着走。
 */
@TableName("reason_code")
@Getter
@Setter
@NoArgsConstructor
public class ReasonCode {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 平台码，统一口径，如 RC-INSUFFICIENT。 */
    private String code;

    /** 码域：AUTH 授权 / PAYOUT 出款 / CHARGEBACK 拒付 / CHANNEL 渠道。 */
    private String scope;

    /** 来源系统：CHAIBANK / VISA / MASTERCARD / UPOP / ALIPAY 等。 */
    private String source;

    /** 来源系统原始码，如 51 / R01。 */
    private String sourceCode;

    /** 中文标题，给运营看。 */
    private String title;

    /** 说明。 */
    private String description;

    /** 处置建议。 */
    private String advice;

    /** 是否启用。 */
    private Boolean active = Boolean.TRUE;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}