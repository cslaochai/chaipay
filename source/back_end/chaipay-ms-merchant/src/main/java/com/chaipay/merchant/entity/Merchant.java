package com.chaipay.merchant.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 商户档案：进件后生成的收款主体，费率、结算币种、风控等级都挂在这一行上。
 * 收单、清算、结算各环节都按 merchantNo 回查本表。
 */
@Entity
@Table(name = "merchant", uniqueConstraints = @UniqueConstraint(columnNames = {"merchant_no"}))
@Getter
@Setter
@NoArgsConstructor
public class Merchant {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 商户号，对外唯一标识，形如 MER20261210103012345。 */
    @Column(name = "merchant_no", nullable = false, length = 40)
    private String merchantNo;

    /** 商户名称，用于展示与部分渠道的风控校验。 */
    @Column(nullable = false, length = 80)
    private String name;

    /** ISO-3166 alpha-2，商户注册地，决定可用通道与合规规则 */
    @Column(nullable = false, length = 2)
    private String country;

    /** 结算币种：清算与出款都以它为准，与交易币种可能不同。 */
    @Column(nullable = false, length = 3)
    private String settlementCurrency;

    /** MCC 行业码，风控与卡组织费率都依赖它 */
    @Column(length = 4)
    private String mcc;

    /** 手续费万分比，250 = 2.50% */
    @Column(nullable = false)
    private int feeRateBps;

    /** 固定手续费（结算币种最小单位） */
    @Column(nullable = false)
    private long fixedFeeMinor;

    /** 风控等级：LOW / NORMAL / HIGH，影响路由与人工审核策略。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Enums.RiskLevel riskLevel = Enums.RiskLevel.NORMAL;

    /** 商户状态：ACTIVE 可收款，SUSPENDED 暂停，CLOSED 注销。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.MerchantStatus status = Enums.MerchantStatus.ACTIVE;

    /** 结算保证金留存比例，万分比，500 = 5%；0 表示不留存。 */
    @Column(name = "reserve_rate_bps", nullable = false)
    private int reserveRateBps = 0;

    /** 保证金观察天数，到期自动释放回待结算。 */
    @Column(name = "reserve_hold_days", nullable = false)
    private int reserveHoldDays = 90;

    /** 进件时间。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 开放平台应用号，商户接 API 时用；由平台在建号时分配。 */
    @Column(name = "app_id", length = 40)
    private String appId;

    /** 异步通知地址（webhook），商户自助维护。 */
    @Column(name = "webhook_url", length = 300)
    private String webhookUrl;

    /** API 密钥，演示项目明文存放；真实系统应加密存储并支持轮换。 */
    @Column(name = "api_secret", length = 64)
    private String apiSecret;
}