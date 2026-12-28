package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 清算文件：银行下发的清算/结算文件在平台侧的留痕，串起「下发 → 投递 → 回执」三段。
 *
 * <p>文件号直接复用清算批次号，使平台文件号能在银行侧按同名指令号追溯；
 * 三段状态用 {@code parseStatus} 承载机读值，由 {@code deliveryStage()} 派生可举证的业务语义：
 * PENDING=已下发 SENT、PARSING=已投递 DELIVERED、PARSED=已回执 ACKED、FAILED=回执失败 REJECTED。
 */
@TableName("clearing_file")
@Getter
@Setter
@NoArgsConstructor
public class ClearingFile {

    /** 解析状态：待回执（已下发）。 */
    public static final String PENDING = "PENDING";
    /** 解析状态：已投递。 */
    public static final String PARSING = "PARSING";
    /** 解析状态：已回执。 */
    public static final String PARSED = "PARSED";
    /** 解析状态：回执失败。 */
    public static final String FAILED = "FAILED";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 文件号，与清算批次号同名，双向可追。 */
    private String fileNo;

    /** 通道编码。 */
    private String channelCode;

    /** 文件类型：TRADE / FEE / CHARGEBACK / SETTLE。 */
    private String fileType;

    /** 清算日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate bizDate;

    /** 清算币种。 */
    private String currency;

    /** 文件名。 */
    private String fileName;

    /** 文件地址 / 投递目标。 */
    private String fileUrl;

    /** 文件校验和，回执时回填，防重复与篡改。 */
    private String fileMd5;

    /** 记录条数。 */
    private int recordCount;

    /** 金额合计（分）。 */
    private long totalAmountMinor;

    /** 解析状态：PENDING / PARSING / PARSED / FAILED。 */
    private String parseStatus = PENDING;

    /** 解析（回执）完成时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime parsedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** 派生三段业务语义：SENT / DELIVERED / ACKED / REJECTED。 */
    public String deliveryStage() {
        return switch (parseStatus == null ? "" : parseStatus) {
            case PENDING -> "SENT";
            case PARSING -> "DELIVERED";
            case PARSED -> "ACKED";
            case FAILED -> "REJECTED";
            default -> "UNKNOWN";
        };
    }
}
