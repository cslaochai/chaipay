package com.chaipay.merchant.compliance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 商户 KYC 审核单：进件后先看材料是否齐全，再定风险等级。 */
@TableName("merchant_kyc")
@Getter
@Setter
@NoArgsConstructor
public class MerchantKyc {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 审核单号。 */
    private String kycNo;

    /** 商户号。 */
    private String merchantNo;

    /** 商户名称。 */
    private String merchantName;

    /** 业务类型。 */
    private String bizType = "ECOMMERCE";

    /** 注册地。 */
    private String country = "CN";

    /** PENDING / APPROVED / REJECTED。 */
    private String status = "PENDING";

    /** LOW / MEDIUM / HIGH。 */
    private String riskLevel;

    /** 材料是否齐全。 */
    private Integer docsOk = 0;

    /** 受益所有人数量。 */
    private Integer uboCount = 0;

    /** 审核人。 */
    private String reviewer;

    /** 审核意见。 */
    private String reviewRemark;

    /** 提交时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submittedAt = LocalDateTime.now();

    /** 审核时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime reviewedAt;
}