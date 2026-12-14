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
 * 银行对账差异：勾对不上的一笔，运营按类型处置。
 *
 * <p>三类差异对应三种动作：BANK_ONLY 银行多钱（先挂账查来路）、
 * PLATFORM_ONLY 平台有钱银行没到（查在途/重推）、AMOUNT_DIFF 金额不符（查手续费/汇率）。
 */
@TableName("bank_recon_diff")
@Getter
@Setter
@NoArgsConstructor
public class BankReconDiff {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 银行文件号。 */
    private String fileNo;

    /** 文件内序号，平台侧缺单为空。 */
    private Integer seq;

    /** 业务单号。 */
    private String refNo;

    /** BANK_ONLY / PLATFORM_ONLY / AMOUNT_DIFF。 */
    private String diffType;

    /** 银行金额（分）。 */
    private Long bankAmountMinor = 0L;

    /** 平台金额（分）。 */
    private Long internalAmountMinor = 0L;

    /** 差额（分）= 银行 - 平台。 */
    private Long diffMinor = 0L;

    /** 说明。 */
    private String remark;

    /** OPEN / RESOLVED。 */
    private String status = "OPEN";

    /** 生成时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}