package com.chaipay.settlement.entity;

import com.chaipay.common.util.id.SnowflakeId;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 暂扣释放流水：一条 hold 可以分多次释放，每次记一行，金额与时间都留痕。
 */
@Entity
@Table(name = "settlement_release",
        uniqueConstraints = @UniqueConstraint(name = "uk_settlement_release_release_no", columnNames = "release_no"),
        indexes = @Index(name = "idx_settlement_release_hold_no", columnList = "hold_no"))
@Getter
@Setter
@NoArgsConstructor
public class SettlementRelease {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 释放号。 */
    @Column(name = "release_no", nullable = false, length = 40)
    private String releaseNo;

    /** 暂扣号。 */
    @Column(name = "hold_no", nullable = false, length = 40)
    private String holdNo;

    /** 本次释放金额（分）。 */
    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(name = "released_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime releasedAt = LocalDateTime.now();

    @Column(name = "created_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
