package com.chaipay.dispute.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 再请款（Representment）：商户举证后，发卡行重新审理，钱可能退回商户。
 *
 * <p>这是商户唯一能翻盘的机会，举证质量直接决定输赢：
 * 物流签收、IP 与设备、AVS/CVV 结果、历史交易记录，缺一项都容易被判负。
 */
@TableName("representment")
@Getter
@Setter
@NoArgsConstructor
public class Representment {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 再请款号。 */
    private String representNo;

    /** 拒付单号。 */
    private String disputeNo;

    /** 金额（分）。 */
    private long amountMinor;

    /** 举证摘要。 */
    private String evidenceSummary;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submittedAt = LocalDateTime.now();

    /** 状态：SUBMITTED / ACCEPTED / REJECTED。 */
    private String status = "SUBMITTED";

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}