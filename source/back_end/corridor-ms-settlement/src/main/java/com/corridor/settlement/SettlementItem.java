package com.corridor.settlement;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "settlement_item", indexes = @Index(name = "idx_item_batch", columnList = "batch_no"))
@Getter
@Setter
@NoArgsConstructor
public class SettlementItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String batchNo;

    @Column(nullable = false, length = 40)
    private String intentNo;

    @Column(nullable = false, length = 40)
    private String attemptNo;

    @Column(nullable = false)
    private long grossMinor;

    @Column(nullable = false)
    private long channelCostMinor;

    @Column(nullable = false)
    private long netMinor;
}
