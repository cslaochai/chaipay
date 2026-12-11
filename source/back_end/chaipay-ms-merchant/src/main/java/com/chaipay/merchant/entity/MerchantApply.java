package com.chaipay.merchant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.chaipay.common.enums.Enums;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 商户进件申请单：链路起点。资料先进这张表，审核通过才落成正式商户。
 * 不直接建商户是有原因的——资质不合格、通道报备失败都需要留痕，商户表只放能收款的。
 */
@TableName("merchant_apply")
@Getter
@Setter
@NoArgsConstructor
public class MerchantApply {

    /** 主键，雪花号，由 MyBatis-Plus 的 ASSIGN_ID 生成。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 申请号。 */
    private String applyNo;

    /** 商户号，审批通过后回填，未通过为空。 */
    private String merchantNo;

    /** 申请类型：NEW / UPGRADE / CHANGE / RE_KYC。 */
    private Enums.ApplyType applyType = Enums.ApplyType.NEW;

    /** 主体类型：ENTERPRISE / INDIVIDUAL / PERSON。 */
    private Enums.ApplySubjectType subjectType = Enums.ApplySubjectType.ENTERPRISE;

    /** 企业名称。 */
    private String companyName;

    /** 统一社会信用代码 / 商业登记号。 */
    private String licenseNo;

    /** 法定代表人。 */
    private String legalName;

    /** 法人证件号。 */
    private String legalIdNo;

    /** 经营范围，外汇真实性审核要看。 */
    private String businessScope;

    /** 联系人。 */
    private String contactName;

    /** 联系电话。 */
    private String contactMobile;

    /** 联系邮箱。 */
    private String contactEmail;

    /** 注册国家/地区。 */
    private String countryCode = "CN";

    /** 行业类别码。 */
    private String mcc;

    /** 进件通道，走通道代进件时填。 */
    private String channelCode;

    /** 通道侧进件流水号。 */
    private String channelApplyNo;

    /** 状态：DRAFT / SUBMITTED / REVIEWING / SUPPLEMENT / CHANNEL_PENDING / APPROVED / REJECTED。 */
    private Enums.ApplyStatus status = Enums.ApplyStatus.SUBMITTED;

    /** 驳回原因或补件说明。 */
    private String rejectReason;

    /** 审核人。 */
    private String reviewer;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submittedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime approvedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt = LocalDateTime.now();
}
