package com.chaipay.ledger.dto;

import com.chaipay.common.enums.Enums;

/**
 * 一条记账指令。金额一律为结算币种的最小单位。
 *
 * @param accountNo   科目编码
 * @param accountName 科目名称，建科目时使用
 * @param accountType 科目类型
 * @param direction   借贷方向
 * @param amountMinor 金额，恒为正
 * @param currency    币种
 */
public record PostingDTO(String accountNo, String accountName, Enums.AccountType accountType,
                         Enums.Direction direction, long amountMinor, String currency) {

    /** 构造一条借方分录。 */
    public static PostingDTO debit(String accountNo, String accountName, Enums.AccountType type,
                                   long amountMinor, String currency) {
        return new PostingDTO(accountNo, accountName, type, Enums.Direction.DEBIT, amountMinor, currency);
    }

    /** 构造一条贷方分录。 */
    public static PostingDTO credit(String accountNo, String accountName, Enums.AccountType type,
                                    long amountMinor, String currency) {
        return new PostingDTO(accountNo, accountName, type, Enums.Direction.CREDIT, amountMinor, currency);
    }
}