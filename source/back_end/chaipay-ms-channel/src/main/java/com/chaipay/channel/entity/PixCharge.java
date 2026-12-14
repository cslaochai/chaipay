package com.chaipay.channel.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * PIX 收款单：巴西的即时转账，扫码或复制粘贴一串 EMV 码就完成付款。
 *
 * <p>和卡不同，PIX 没有授权/请款两段，只有「待付 → 已付」，
 * 所以它不挂在 payment_attempt 的授权状态机里，而是独立一张收款单。
 */
@TableName("pix_charge")
@Getter
@Setter
@NoArgsConstructor
public class PixCharge {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 收款单号。 */
    private String chargeNo;

    /** 支付尝试号。 */
    private String attemptNo;

    /** PIX 交易标识（txid），最长 35 位字母数字。 */
    private String txid;

    /** 二维码内容（EMV 串）。 */
    private String qrCode;

    /** 金额（分）。 */
    private long amountMinor;

    /** 过期时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expireAt;

    /** 状态：ACTIVE / PAID / EXPIRED / REFUNDED。 */
    private String status = "ACTIVE";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}