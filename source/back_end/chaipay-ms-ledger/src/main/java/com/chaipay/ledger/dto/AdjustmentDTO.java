package com.chaipay.ledger.dto;

import com.chaipay.common.enums.Enums;

import java.time.LocalDate;

/**
 * 调账申请入参。
 *
 * @param adjustType  类型：SHORT / LONG / FEE_FIX / FX_DIFF / MANUAL
 * @param refNo       来源单号，可空
 * @param merchantNo  涉及商户，可空
 * @param accountNo   调账科目
 * @param direction   方向：DEBIT / CREDIT
 * @param amountMinor 金额（分）
 * @param currency    币种
 * @param reason      调账原因，必填
 * @param bizDate     业务日期，空取当天
 */
public record AdjustmentDTO(String adjustType, String refNo, String merchantNo, String accountNo,
                            Enums.Direction direction, long amountMinor, String currency,
                            String reason, LocalDate bizDate) {
}