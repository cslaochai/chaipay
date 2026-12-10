package com.chaipay.dispute.dto;

/**
 * 举证入参。
 *
 * @param note 本次提交的证据说明，可为空
 */
public record DisputeEvidenceDTO(String note) {
}