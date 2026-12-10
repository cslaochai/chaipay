package com.chaipay.ledger.entity;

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
 * 账本分录，只追加不修改。退货/拒付一律用反向分录，不做「改原记录」。
 * 余额永远由分录汇总得出，避免出现「余额字段和明细对不上」的经典事故。
 */
@Entity
@Table(name = "ledger_entry",
        uniqueConstraints = @UniqueConstraint(name = "uk_entry_no", columnNames = {"entry_no"}),
        indexes = {
                @Index(name = "idx_entry_txn", columnList = "txn_id"),
                @Index(name = "idx_entry_account", columnList = "account_no")
        })
@Getter
@Setter
@NoArgsConstructor
public class LedgerEntry {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 分录号，单条分录的唯一标识。 */
    @Column(name = "entry_no", nullable = false, length = 40)
    private String entryNo;

    /** 记账批次号：同一笔业务的借贷分录共享一个 txnId。 */
    @Column(nullable = false, length = 40)
    private String txnId;

    /** 科目编码。 */
    @Column(nullable = false, length = 120)
    private String accountNo;

    /** 借贷方向。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Enums.Direction direction;

    /** 金额，恒为正，方向由 direction 表达。 */
    @Column(nullable = false)
    private long amountMinor;

    /** 币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 业务类型：请款、退款、清算、出款、拒付、换汇等。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.LedgerBizType bizType;

    /** 关联业务单号：intentNo / refundNo / batchNo */
    @Column(nullable = false, length = 60)
    private String refNo;

    /** 记账时间。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}