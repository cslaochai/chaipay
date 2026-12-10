package com.chaipay.settlement;

import com.chaipay.common.id.SnowflakeId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 出款明细：商户问「为什么少了两万块」时的唯一答案。
 * TRADE 正数、REFUND/CHARGEBACK/FEE 负数、ADJUST 补差，合计等于出款净额。
 */
@Entity
@Table(name = "payout_item", indexes = {
        @Index(name = "idx_payout_item_no", columnList = "payout_no"),
        @Index(name = "idx_payout_item_source", columnList = "source_no")
})
@Getter
@Setter
@NoArgsConstructor
public class PayoutItem {

    public static final String TRADE = "TRADE";
    public static final String REFUND = "REFUND";
    public static final String CHARGEBACK = "CHARGEBACK";
    public static final String FEE = "FEE";
    public static final String ADJUST = "ADJUST";
    public static final String FX = "FX";

    @Id
    @SnowflakeId
    private Long id;

    @Column(nullable = false, length = 40)
    private String payoutNo;

    @Column(nullable = false, length = 16)
    private String sourceType;

    @Column(nullable = false, length = 60)
    private String sourceNo;

    @Column(nullable = false)
    private LocalDate bizDate;

    @Column(nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private long amountSettleMinor;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
