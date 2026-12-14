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
 * 银行对账文件（平台侧登记）：一份银行文件一行。
 *
 * <p>和渠道对账（ReconRecord）是两层事：渠道对账对的是「卡组织说收了多少」，
 * 这里对的是「银行真把钱记进备付金户没有」，后者才是资金实数。
 */
@TableName("bank_recon_file")
@Getter
@Setter
@NoArgsConstructor
public class BankReconFile {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 银行文件号。 */
    private String fileNo;

    /** 银行法人号，境内 CHB-CN / 境外 CHB-SG。 */
    private String orgNo;

    /** 业务日期。 */
    private LocalDate bizDate;

    /** 文件名。 */
    private String fileName;

    /** 银行文件明细笔数。 */
    private Integer lineCount = 0;

    /** 贷记合计（分）。 */
    private Long creditMinor = 0L;

    /** 借记合计（分）。 */
    private Long debitMinor = 0L;

    /** 银行校验值。 */
    private String checksum;

    /** 头尾与校验值是否通过。 */
    private Boolean checksumOk = false;

    /** 勾对成功手数。 */
    private Integer matchedCount = 0;

    /** 差异笔数。 */
    private Integer diffCount = 0;

    /** PARSED 已解析 / REJECTED 校验失败。 */
    private String status = "PARSED";

    /** 拉取时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime fetchTime = LocalDateTime.now();
}