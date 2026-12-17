package com.chaipay.approval.service;

/**
 * 提交审批时的入参：业务单号、申请原因、申请人。
 * 具体金额、标题由执行器回查业务单据后填写，避免前端传什么就信什么。
 */
public record SubmitCommand(String bizNo, String reason, String applicant) {
}
