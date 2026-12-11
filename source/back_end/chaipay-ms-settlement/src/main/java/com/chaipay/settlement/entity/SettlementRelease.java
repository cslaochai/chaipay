package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 暂扣释放流水：一条 hold 可以分多次释放，每次记一行，金额与时间都留痕。
 */
@TableName("settlement_release")
@Getter
@Setter
@NoArgsConstructor
public class SettlementRelease {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 释放号。 */
    private String releaseNo;

    /** 暂扣号。 */
    private String holdNo;

    /** 本次释放金额（分）。 */
    private Long amountMinor;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime releasedAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
