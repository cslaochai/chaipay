package com.chaipay.settlement.subscription.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 代扣授权（mandate）：客户对某套餐的一次签约，平台据此按期发起扣款。
 *
 * <p>客户标识只存脱敏引用，不落原始卡号；真实实现里这里是卡组织的 token 或账户协议号。
 */
@TableName("sub_mandate")
@Getter
@Setter
@NoArgsConstructor
public class SubMandate {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 授权号。 */
    private String mandateNo;

    /** 套餐号。 */
    private String planNo;

    /** 商户号。 */
    private String merchantNo;

    /** 客户标识（脱敏引用）。 */
    private String customerRef;

    /** 扣款方式：CARD / ACCOUNT。 */
    private String payMethod = "CARD";

    /** ACTIVE / PAUSED / CANCELLED。 */
    private String status = "ACTIVE";

    /** 下次扣款时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime nextChargeAt;

    /** 连续失败次数，成功一次清零。 */
    private Integer retryCount = 0;

    /** 上次扣款时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastChargeAt;

    /** 签约时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}