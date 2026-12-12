package com.chaipay.payment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 幂等记录。(merchant_no, idem_key) 唯一约束是防重复扣款的最后一道闸：
 * 并发下靠数据库唯一索引，而不是「先 select 再 insert」。
 */
@TableName("idempotency_record")
@Getter
@Setter
@NoArgsConstructor
public class IdempotencyRecord {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("merchant_no")
    private String merchantNo;

    @TableField("idem_key")
    private String idemKey;

    /** 请求体指纹：同一个 key 换了金额必须拒绝，而不是返回旧结果 */
    private String requestHash;

    private Enums.IdempotencyStatus status = Enums.IdempotencyStatus.IN_PROGRESS;

    /** 成功后缓存业务单据号，重复请求直接回放 */
    private String responseRef;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expiresAt = LocalDateTime.now().plusHours(24);
}
