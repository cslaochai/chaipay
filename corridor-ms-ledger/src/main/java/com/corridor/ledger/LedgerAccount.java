package com.corridor.ledger;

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

@Entity
@Table(name = "ledger_account", uniqueConstraints = @UniqueConstraint(name = "uk_account_no", columnNames = {"account_no"}))
@Getter
@Setter
@NoArgsConstructor
public class LedgerAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_no", nullable = false, length = 120)
    private String accountNo;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.AccountType type;

    @Column(nullable = false, length = 3)
    private String currency;

    /** 账户归属：渠道编码 / 商户号 / PLATFORM */
    @Column(length = 60)
    private String ownerRef;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
