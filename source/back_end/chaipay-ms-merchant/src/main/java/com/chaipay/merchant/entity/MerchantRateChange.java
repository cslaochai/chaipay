package com.chaipay.merchant.entity;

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
 * 商户费率变更申请：改价不再直接落 merchant 表，先申请、再审核、通过后才生效。
 *
 * <p>一条申请把调整前后的费率与固定手续费都记下来，驳回也留痕；
 * 审核通过时由服务层把新费率写回商户，并把生效时间记为审核通过时间。
 * 这样谁申请的、谁批的、什么时候生效，都能从这一行查出来。
 */
@Entity
@Table(name = "merchant_rate_change",
        uniqueConstraints = @UniqueConstraint(columnNames = {"change_no"}))
@Getter
@Setter
@NoArgsConstructor
public class MerchantRateChange {

    /** 主键，雪花号。 */
    @Id
    @SnowflakeId
    private Long id;

    /** 变更单号，对外唯一，形如 FRC20261210103012345。 */
    @Column(name = "change_no", nullable = false, length = 40)
    private String changeNo;

    /** 商户号。 */
    @Column(name = "merchant_no", nullable = false, length = 40)
    private String merchantNo;

    /** 调整前费率（万分比）。 */
    @Column(name = "before_rate_bps", nullable = false)
    private int beforeRateBps;

    /** 调整后费率（万分比）。 */
    @Column(name = "after_rate_bps", nullable = false)
    private int afterRateBps;

    /** 调整前固定手续费（结算币种最小单位）。 */
    @Column(name = "before_fixed_fee_minor", nullable = false)
    private long beforeFixedFeeMinor;

    /** 调整后固定手续费（结算币种最小单位）。 */
    @Column(name = "after_fixed_fee_minor", nullable = false)
    private long afterFixedFeeMinor;

    /** 变更原因，审核时的主要依据。 */
    @Column(nullable = false, length = 300)
    private String reason;

    /** 状态：PENDING 待审核 / APPROVED 已通过 / REJECTED 已驳回。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.RateChangeStatus status = Enums.RateChangeStatus.PENDING;

    /** 申请人。 */
    @Column(name = "requested_by", nullable = false, length = 40)
    private String requestedBy;

    /** 申请时间。 */
    @Column(name = "requested_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime requestedAt = LocalDateTime.now();

    /** 审核人。 */
    @Column(name = "reviewed_by", length = 40)
    private String reviewedBy;

    /** 审核时间。 */
    @Column(name = "reviewed_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime reviewedAt;

    /** 审核意见。 */
    @Column(name = "review_remark", length = 300)
    private String reviewRemark;

    /** 生效时间：申请时为提交时间占位，审核通过后改为通过时间。 */
    @Column(name = "effective_at", nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveAt = LocalDateTime.now();
}