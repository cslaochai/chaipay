package com.chaipay.open.wallet.account.entity;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 支付账户：余额的「当前值」只在这张表上，明细一律看 pay_account_txn。
 *
 * <p>金额存「分」的 long。余额字段不是账，是流水累加出来的缓存——两者对不上时以流水为准，
 * 差错一律走反向流水纠正，不许直接改余额字段。
 *
 * <p>所有者分三类：BUYER（买家钱包）、MERCHANT（商户结算）、PLATFORM（平台待清算）。
 * 三类账户结构相同、用途不同，靠 ownerType 区分，避免给每种主体开一套表。
 */
@Entity
@Table(name = "pay_account",
        uniqueConstraints = @UniqueConstraint(name = "uk_pay_account_no", columnNames = {"account_no"}),
        indexes = @Index(name = "idx_pay_account_owner", columnList = "owner_type,owner_id"))
@Getter
@Setter
@NoArgsConstructor
public class PayAccount {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 账户号：ACC + 毫秒时间戳 + 随机，展示给运营看 */
    @Column(name = "account_no", nullable = false, length = 40)
    private String accountNo;

    /** BUYER / MERCHANT / PLATFORM */
    @Column(name = "owner_type", nullable = false, length = 16)
    private String ownerType;

    /** 买家是患者号、商户是商户号、平台固定 PLATFORM */
    @Column(name = "owner_id", nullable = false, length = 64)
    private String ownerId;

    /** 主体名称，展示用。 */
    @Column(name = "owner_name", nullable = false, length = 64)
    private String ownerName;

    /** 币种，一个主体一种币种开一个账户。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 可用余额（分） */
    @Column(name = "available_minor", nullable = false)
    private long availableMinor;

    /** 冻结余额（分）：已下单未支付、提现在途都记在这里 */
    @Column(name = "frozen_minor", nullable = false)
    private long frozenMinor;

    /** ACTIVE / FROZEN（只进不出）/ CLOSED */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.PayAccountStatus status = Enums.PayAccountStatus.ACTIVE;

    /** 单笔限额（分），0 表示不限额 */
    @Column(name = "single_limit_minor", nullable = false)
    private long singleLimitMinor;

    /** 日累计限额（分），按自然日统计充值成功额；0 表示不限额 */
    @Column(name = "daily_limit_minor", nullable = false)
    private long dailyLimitMinor;

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();

    /**
     * 账户总额 = 可用余额 + 冻结余额。
     */
    public long totalMinor() {
        return availableMinor + frozenMinor;
    }
}
