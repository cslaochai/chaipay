package com.chaipay.settlement.entity;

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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 一条对账结果。差错不「调平」，只标记状态并挂账等人工处理——
 * 直接把差异抹掉是最典型的掩盖事故。
 */
@Entity
@Table(name = "recon_record",
        uniqueConstraints = @UniqueConstraint(name = "uk_recon_id", columnNames = {"recon_id"}),
        indexes = @Index(name = "idx_recon_date", columnList = "recon_date"))
@Getter
@Setter
@NoArgsConstructor
public class ReconRecord {

    /** 主键。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 对账号。 */
    @Column(name = "recon_id", nullable = false, length = 50)
    private String reconId;

    /** 对账日期。 */
    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate reconDate;

    /** 渠道编码。 */
    @Column(nullable = false, length = 40)
    private String channelCode;

    /** 币种。 */
    @Column(nullable = false, length = 3)
    private String currency;

    /** 渠道侧参考号。 */
    @Column(length = 64)
    private String channelRef;

    /** 本地支付单号。 */
    @Column(length = 40)
    private String intentNo;

    /** 本地渠道尝试号。 */
    @Column(length = 40)
    private String attemptNo;

    /** 本地金额。 */
    @Column(nullable = false)
    private long internalAmountMinor;

    /** 渠道金额。 */
    @Column(nullable = false)
    private long channelAmountMinor;

    /** 本地手续费。 */
    @Column(nullable = false)
    private long internalFeeMinor;

    /** 渠道手续费。 */
    @Column(nullable = false)
    private long channelFeeMinor;

    /** 差异金额，非 0 即为差错。 */
    @Column(nullable = false)
    private long diffMinor;

    /** 对账结果：平账 / 长款 / 短款 / 待处理。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.ReconStatus status;

    /** 备注。 */
    @Column(length = 200)
    private String remark;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 差错处理时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime resolvedAt;
}
