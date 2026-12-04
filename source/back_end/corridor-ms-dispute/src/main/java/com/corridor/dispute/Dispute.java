package com.corridor.dispute;

import com.corridor.common.Enums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 拒付（chargeback）。资金在开案时就先从商户待结算扣回，
 * 判赢才退回——这就是为什么新商户要有保证金/rolling reserve。
 */
@Entity
@Table(name = "dispute",
        uniqueConstraints = @UniqueConstraint(name = "uk_dispute_no", columnNames = {"dispute_no"}),
        indexes = @Index(name = "idx_dispute_intent", columnList = "intent_no"))
@Getter
@Setter
@NoArgsConstructor
public class Dispute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "dispute_no", nullable = false, length = 40)
    private String disputeNo;

    @Column(nullable = false, length = 40)
    private String intentNo;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    @Column(nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    /** 卡组织原因码：欺诈、未收到货、重复扣款等 */
    @Column(nullable = false, length = 10)
    private String reasonCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.DisputeStatus status;

    /** 举证截止日，过期视为接受拒付 */
    @Column(nullable = false)
    private LocalDateTime evidenceDeadline;

    @Column(nullable = false)
    private LocalDateTime openedAt = LocalDateTime.now();

    private LocalDateTime resolvedAt;

    @Column(length = 300)
    private String note;
}
