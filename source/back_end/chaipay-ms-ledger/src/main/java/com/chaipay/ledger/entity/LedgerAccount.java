package com.chaipay.ledger.entity;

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
 * 会计科目：账本的「行」定义，编码本身带类型前缀（A- 资产 / L- 负债 / R- 收入），
 * 余额不落库，一律由分录汇总得出。
 */
@Entity
@Table(name = "ledger_account", uniqueConstraints = @UniqueConstraint(name = "uk_account_no", columnNames = {"account_no"}))
@Getter
@Setter
@NoArgsConstructor
public class LedgerAccount {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 科目编码，如 A-RECV:CARD_A:USD、L-PAYABLE:MER001:USD。 */
    @Column(name = "account_no", nullable = false, length = 120)
    private String accountNo;

    /** 科目名称，给人看的，如「商户待结算」。 */
    @Column(nullable = false, length = 120)
    private String name;

    /** 科目类型，决定余额方向的解读方式。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.AccountType type;

    /** 科目币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 账户归属：渠道编码 / 商户号 / PLATFORM */
    @Column(length = 60)
    private String ownerRef;

    /** 首次建科目时间。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}