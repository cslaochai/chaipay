package com.chaipay.dispute.dto;

/**
 * 举证入参。
 *
 * @param note    本次提交的证据说明，可为空
 * @param docType 材料类型（SIGNATURE / LOGISTICS / IP / AUTH_RECORD / INVOICE），可为空
 * @param fileUrl 材料地址，可为空；与 docType 同时给出时落一条举证材料凭证
 */
public record DisputeEvidenceDTO(String note, String docType, String fileUrl) {
}