package com.chaipay.open.wallet.trade.entity;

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
 * 异步通知投递任务。真实平台的通知是「至少一次」：失败要重试，商户要能承受重复。
 * 这张表就是重试队列，也是排查「钱到了但单没入账」时的第一现场。
 */
@TableName("chaipay_notify_task")
@Getter
@Setter
@NoArgsConstructor
public class ChaipayNotifyTask {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("trade_no")
    private String tradeNo;

    private int attempt = 0;

    private Enums.ChaipayNotifyStatus state = Enums.ChaipayNotifyStatus.PENDING;

    /**
     * 通知报文整条 JSON，含 RSA2 签名（光签名就 300+ 字节）。
     * 库里对应列必须是 LONGTEXT（见 docs/schema.sql）：写成 varchar(255) 时，
     * 付款成功写通知任务那一步就 Data too long，钱收了、单没入账、还报「系统异常」。
     */
    @TableField("payload")
    private String payload;

    @TableField("last_response")
    private String lastResponse;

    @TableField("next_retry_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime nextRetryAt = LocalDateTime.now();

    @TableField("created_at")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
