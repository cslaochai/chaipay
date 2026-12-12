package com.chaipay.open.wallet.account.entity;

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
 * 支付账户：余额的「当前值」只在这张表上，明细一律看 pay_account_txn。
 *
 * <p>金额存「分」的 long。余额字段不是账，是流水累加出来的缓存——两者对不上时以流水为准，
 * 差错一律走反向流水纠正，不许直接改余额字段。
 *
 * <p>所有者分三类：BUYER（买家钱包）、MERCHANT（商户结算）、PLATFORM（平台待清算）。
 * 三类账户结构相同、用途不同，靠 ownerType 区分，避免给每种主体开一套表。
 */
@TableName("pay_account")
@Getter
@Setter
@NoArgsConstructor
public class PayAccount {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 账户号：ACC + 毫秒时间戳 + 随机，展示给运营看 */
    @TableField("account_no")
    private String accountNo;

    /** BUYER / MERCHANT / PLATFORM */
    @TableField("owner_type")
    private String ownerType;

    /** 买家是患者号、商户是商户号、平台固定 PLATFORM */
    @TableField("owner_id")
    private String ownerId;

    /** 主体名称，展示用。 */
    @TableField("owner_name")
    private String ownerName;

    /** 币种，一个主体一种币种开一个账户。 */
    private String currency;

    /** 可用余额（分） */
    @TableField("available_minor")
    private long availableMinor;

    /** 冻结余额（分）：已下单未支付、提现在途都记在这里 */
    @TableField("frozen_minor")
    private long frozenMinor;

    /** ACTIVE / FROZEN（只进不出）/ CLOSED */
    private Enums.PayAccountStatus status = Enums.PayAccountStatus.ACTIVE;

    /** 单笔限额（分），0 表示不限额 */
    @TableField("single_limit_minor")
    private long singleLimitMinor;

    /** 日累计限额（分），按自然日统计充值成功额；0 表示不限额 */
    @TableField("daily_limit_minor")
    private long dailyLimitMinor;

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @TableField("updated_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();

    /**
     * 账户总额 = 可用余额 + 冻结余额。
     */
    public long totalMinor() {
        return availableMinor + frozenMinor;
    }
}
