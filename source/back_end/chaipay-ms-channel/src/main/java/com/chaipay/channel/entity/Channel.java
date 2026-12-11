package com.chaipay.channel.entity;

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
import java.util.Arrays;
import java.util.List;

/**
 * 渠道（通道）配置：一条记录代表一个可用的收单通道，路由按成本、成功率、优先级在这里挑一条。
 *
 * <p>支持币种与国家用逗号分隔的字符串存，读的时候拆成 List，避免为演示系统再建两张关联表。
 */
@Entity
@Table(name = "channel", uniqueConstraints = @UniqueConstraint(columnNames = {"code"}))
@Getter
@Setter
@NoArgsConstructor
public class Channel {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 通道编码，全局唯一，如 CARD_A / WALLET_SG / STRIPE_MAIN。 */
    @Column(nullable = false, length = 40)
    private String code;

    /** 通道显示名。 */
    @Column(nullable = false, length = 80)
    private String name;

    /** 通道类型：卡收单、本地钱包、银行清算。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.ChannelType type;

    /** 逗号分隔的 ISO 币种 */
    @Column(nullable = false, length = 200)
    private String supportedCurrencies;

    /** 逗号分隔的 ISO 国家，* 表示全球 */
    @Column(nullable = false, length = 200)
    private String supportedCountries;

    /** 渠道成本，万分比。路由的成本维度直接用它 */
    @Column(nullable = false)
    private int costBps;

    /** 历史授权成功率 0~1，生产上来自滑动窗口统计 */
    @Column(nullable = false)
    private double authRate;

    /** 优先级，同分时大的优先，用于人工强制主推某条通道。 */
    @Column(nullable = false)
    private int priority;

    /** 运行状态：ACTIVE / SUSPENDED / DOWN，非 ACTIVE 不参与路由。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.ChannelStatus status = Enums.ChannelStatus.ACTIVE;

    /**
     * 是否参与通用路由。chaipay 这类「专属支付产品」通道只能由产品模块指定，
     * 不能被卡支付的路由选中 —— 否则一笔卡单会被路由到扫码产品上。
     * 老数据该列为 null，按「可路由」处理。
     */
    @Column
    private Boolean routable = Boolean.TRUE;

    /** 熔断开关：开启后路由跳过该通道，等人工或探活恢复。 */
    @Column(nullable = false)
    private boolean circuitOpen = false;

    /** 创建时间。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 是否可参与通用路由，null 视为可路由。 */
    public boolean isRoutable() {
        return routable == null || routable;
    }

    /** 支持的币种列表（大写去空格）。 */
    public List<String> currencyList() {
        return Arrays.stream(supportedCurrencies.split(",")).map(String::trim).map(String::toUpperCase).toList();
    }

    /** 支持的国家列表（大写去空格）。 */
    public List<String> countryList() {
        return Arrays.stream(supportedCountries.split(",")).map(String::trim).map(String::toUpperCase).toList();
    }

    /** 是否支持指定币种。 */
    public boolean supportsCurrency(String currency) {
        return currencyList().contains(currency.toUpperCase());
    }

    /** 是否支持指定国家，* 视为全球通吃。 */
    public boolean supportsCountry(String country) {
        List<String> list = countryList();
        return list.contains("*") || list.contains(country == null ? "" : country.toUpperCase());
    }
}