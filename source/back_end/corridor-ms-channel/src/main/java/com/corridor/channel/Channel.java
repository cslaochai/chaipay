package com.corridor.channel;

import com.corridor.common.Enums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

@Entity
@Table(name = "channel", uniqueConstraints = @UniqueConstraint(columnNames = {"code"}))
@Getter
@Setter
@NoArgsConstructor
public class Channel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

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

    @Column(nullable = false)
    private int priority;

    @Column(nullable = false, length = 12)
    private String status = "ACTIVE";

    /**
     * 是否参与通用路由。chaipay 这类「专属支付产品」通道只能由产品模块指定，
     * 不能被卡支付的路由选中 —— 否则一笔卡单会被路由到扫码产品上。
     * 老数据该列为 null，按「可路由」处理。
     */
    @Column
    private Boolean routable = Boolean.TRUE;

    public boolean isRoutable() {
        return routable == null || routable;
    }

    @Column(nullable = false)
    private boolean circuitOpen = false;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public List<String> currencyList() {
        return Arrays.stream(supportedCurrencies.split(",")).map(String::trim).map(String::toUpperCase).toList();
    }

    public List<String> countryList() {
        return Arrays.stream(supportedCountries.split(",")).map(String::trim).map(String::toUpperCase).toList();
    }

    public boolean supportsCurrency(String currency) {
        return currencyList().contains(currency.toUpperCase());
    }

    public boolean supportsCountry(String country) {
        List<String> list = countryList();
        return list.contains("*") || list.contains(country == null ? "" : country.toUpperCase());
    }
}
