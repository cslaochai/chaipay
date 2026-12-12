package com.chaipay.merchant.entity;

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
 * 商户档案：进件后生成的收款主体，费率、结算币种、风控等级都挂在这一行上。
 * 收单、清算、结算各环节都按 merchantNo 回查本表。
 */
@TableName("merchant")
@Getter
@Setter
@NoArgsConstructor
public class Merchant {

    /** 主键，雪花号。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 商户号，对外唯一标识，形如 MER20261210103012345。 */
    @TableField("merchant_no")
    private String merchantNo;

    /** 商户名称，用于展示与部分渠道的风控校验。 */
    private String name;

    /** ISO-3166 alpha-2，商户注册地，决定可用通道与合规规则 */
    private String country;

    /** 结算币种：清算与出款都以它为准，与交易币种可能不同。 */
    private String settlementCurrency;

    /** MCC 行业码，风控与卡组织费率都依赖它 */
    private String mcc;

    /** 手续费万分比，250 = 2.50% */
    private int feeRateBps;

    /** 固定手续费（结算币种最小单位） */
    private long fixedFeeMinor;

    /** 风控等级：LOW / NORMAL / HIGH，影响路由与人工审核策略。 */
    private Enums.RiskLevel riskLevel = Enums.RiskLevel.NORMAL;

    /** 商户状态：ACTIVE 可收款，SUSPENDED 暂停，CLOSED 注销。 */
    private Enums.MerchantStatus status = Enums.MerchantStatus.ACTIVE;

    /** 结算保证金留存比例，万分比，500 = 5%；0 表示不留存。 */
    @TableField("reserve_rate_bps")
    private int reserveRateBps = 0;

    /** 保证金观察天数，到期自动释放回待结算。 */
    @TableField("reserve_hold_days")
    private int reserveHoldDays = 90;

    /** 进件时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 开放平台应用号，商户接 API 时用；由平台在建号时分配。 */
    @TableField("app_id")
    private String appId;

    /** 异步通知地址（webhook），商户自助维护。 */
    @TableField("webhook_url")
    private String webhookUrl;

    /** API 密钥，演示项目明文存放；真实系统应加密存储并支持轮换。 */
    @TableField("api_secret")
    private String apiSecret;

    /**
     * 结算周期：T1 次日、T3 三日、WEEKLY 每周固定日。
     * 主流收单机构都把它放在「结算设置」里由商户申请、平台生效，这里存商户当前生效口径。
     */
    @TableField("settle_cycle")
    private String settleCycle = "T1";

    /** 自动打款：开启后按周期把待结算余额打到结算卡，关闭则只能等平台手工出款。 */
    @TableField("auto_payout")
    private Boolean autoPayout = true;

    /** 起结金额（最小币种单位）：不足此额度的余额顺延到下一周期，避免手续费吃掉小额结算。 */
    @TableField("min_payout_minor")
    private long minPayoutMinor = 0;
}
