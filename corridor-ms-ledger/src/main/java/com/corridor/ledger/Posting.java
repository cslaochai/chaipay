package com.corridor.ledger;

import com.corridor.common.Enums;

/**
 * 一条记账指令。金额一律为结算币种的最小单位。
 */
public record Posting(String accountNo, String accountName, Enums.AccountType accountType,
                      Enums.Direction direction, long amountMinor, String currency) {

    public static Posting debit(String accountNo, String accountName, Enums.AccountType type,
                                long amountMinor, String currency) {
        return new Posting(accountNo, accountName, type, Enums.Direction.DEBIT, amountMinor, currency);
    }

    public static Posting credit(String accountNo, String accountName, Enums.AccountType type,
                                 long amountMinor, String currency) {
        return new Posting(accountNo, accountName, type, Enums.Direction.CREDIT, amountMinor, currency);
    }
}
