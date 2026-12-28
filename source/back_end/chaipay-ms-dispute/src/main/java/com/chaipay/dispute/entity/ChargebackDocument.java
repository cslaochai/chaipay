package com.chaipay.dispute.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 拒付举证材料：卡组织要看的证据文件，一条记录对应一份材料。 */
@TableName("chargeback_document")
@Getter
@Setter
@NoArgsConstructor
public class ChargebackDocument {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 材料号。 */
    private String docNo;

    /** 拒付单号。 */
    private String disputeNo;

    /** 类型：SIGNATURE / LOGISTICS / IP / AUTH_RECORD / INVOICE。 */
    private String docType;

    /** 文件地址。 */
    private String fileUrl;

    /** 上传时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime uploadedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
