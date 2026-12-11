package com.chaipay.payment.entity;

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
 * 幂等记录。(merchant_no, idem_key) 唯一约束是防重复扣款的最后一道闸：
 * 并发下靠数据库唯一索引，而不是「先 select 再 insert」。
 */
@Entity
@Table(name = "idempotency_record",
        uniqueConstraints = @UniqueConstraint(name = "uk_idem", columnNames = {"merchant_no", "idem_key"}),
        indexes = @Index(name = "idx_idem_expire", columnList = "expires_at"))
@Getter
@Setter
@NoArgsConstructor
public class IdempotencyRecord {

    @Id
    @SnowflakeId
    private Long id;

    @Column(name = "merchant_no", nullable = false, length = 40)
    private String merchantNo;

    @Column(name = "idem_key", nullable = false, length = 80)
    private String idemKey;

    /** 请求体指纹：同一个 key 换了金额必须拒绝，而不是返回旧结果 */
    @Column(nullable = false, length = 64)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Enums.IdempotencyStatus status = Enums.IdempotencyStatus.IN_PROGRESS;

    /** 成功后缓存业务单据号，重复请求直接回放 */
    @Column(length = 80)
    private String responseRef;

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expiresAt = LocalDateTime.now().plusHours(24);
}
