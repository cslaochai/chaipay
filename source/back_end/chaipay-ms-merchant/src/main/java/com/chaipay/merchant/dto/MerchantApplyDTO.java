package com.chaipay.merchant.dto;

/**
 * 进件提交 / 补件表单。补件时除了状态，其余字段都可改。
 *
 * @param applyType     申请类型，空视为 NEW
 * @param subjectType   主体类型，空视为 ENTERPRISE
 * @param companyName   企业名称
 * @param licenseNo     执照号
 * @param legalName     法人
 * @param legalIdNo     法人证件号
 * @param businessScope 经营范围
 * @param contactName   联系人
 * @param contactMobile 联系电话
 * @param contactEmail  联系邮箱
 * @param countryCode   注册国家
 * @param mcc           行业类别码
 * @param channelCode   进件通道
 */
public record MerchantApplyDTO(String applyType, String subjectType, String companyName, String licenseNo,
                               String legalName, String legalIdNo, String businessScope,
                               String contactName, String contactMobile, String contactEmail,
                               String countryCode, String mcc, String channelCode) {
}
