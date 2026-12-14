package com.chaipay.ledger.vo;

/**
 * 科目余额行。
 *
 * @param accountNo  科目编码
 * @param currency   币种
 * @param debitMinor 借方发生额（分）
 * @param creditMinor 贷方发生额（分）
 * @param balanceMinor 余额（分，借减贷）
 */
public record AccountBalanceVO(String accountNo, String currency, long debitMinor,
                               long creditMinor, long balanceMinor) {
}