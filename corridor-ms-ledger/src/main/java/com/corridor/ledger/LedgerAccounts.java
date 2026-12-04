package com.corridor.ledger;

import com.corridor.common.Enums;

/**
 * 账务账户命名集中在一处，避免各业务方各写一套前缀导致对账时对不上账户。
 */
public final class LedgerAccounts {

    private LedgerAccounts() {
    }

    public static String channelReceivable(String channelCode, String currency) {
        return "A-RECV:" + channelCode + ":" + currency;
    }

    public static String merchantPayable(String merchantNo, String currency) {
        return "L-PAYABLE:" + merchantNo + ":" + currency;
    }

    public static String platformCash(String currency) {
        return "A-CASH:PLATFORM:" + currency;
    }

    public static String feeRevenue(String currency) {
        return "R-FEE:" + currency;
    }

    public static String channelCostPayable(String currency) {
        return "L-CHANNEL-FEE:" + currency;
    }

    public static String disputeFeeRevenue(String currency) {
        return "R-DISPUTE:" + currency;
    }

    public static String fxSpreadRevenue(String currency) {
        return "R-FX-SPREAD:" + currency;
    }

    public static Enums.AccountType typeOf(String accountNo) {
        if (accountNo.startsWith("A-")) {
            return Enums.AccountType.ASSET;
        }
        if (accountNo.startsWith("L-")) {
            return Enums.AccountType.LIABILITY;
        }
        if (accountNo.startsWith("R-")) {
            return Enums.AccountType.REVENUE;
        }
        return Enums.AccountType.EXPENSE;
    }
}
