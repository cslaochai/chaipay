package com.corridor.merchant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "merchant", uniqueConstraints = @UniqueConstraint(columnNames = {"merchant_no"}))
@Getter
@Setter
@NoArgsConstructor
public class Merchant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "merchant_no", nullable = false, length = 40)
    private String merchantNo;

    @Column(nullable = false, length = 80)
    private String name;

    /** ISO-3166 alpha-2，商户注册地，决定可用通道与合规规则 */
    @Column(nullable = false, length = 2)
    private String country;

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

    @Column(nullable = false, length = 10)
    private String riskLevel = "NORMAL";

    @Column(nullable = false, length = 12)
    private String status = "ACTIVE";

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
