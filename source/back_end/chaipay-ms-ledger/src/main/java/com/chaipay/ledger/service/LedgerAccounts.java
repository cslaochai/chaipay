package com.chaipay.ledger.service;

import com.chaipay.common.enums.Enums;

/**
 * 账务账户命名集中在一处，避免各业务方各写一套前缀导致对账时对不上账户。
 */
public final class LedgerAccounts {

    private LedgerAccounts() {
    }

    /** 资产：渠道应收（已授权未清算）。 */
    public static String channelReceivable(String channelCode, String currency) {
        return "A-RECV:" + channelCode + ":" + currency;
    }

    /** 负债：商户待结算。 */
    public static String merchantPayable(String merchantNo, String currency) {
        return "L-PAYABLE:" + merchantNo + ":" + currency;
    }

    /** 资产：平台备付金现金。 */
    public static String platformCash(String currency) {
        return "A-CASH:PLATFORM:" + currency;
    }

    /** 收入：手续费收入。 */
    public static String feeRevenue(String currency) {
        return "R-FEE:" + currency;
    }

    /** 负债：应付渠道成本。 */
    public static String channelCostPayable(String currency) {
        return "L-CHANNEL-FEE:" + currency;
    }

    /** 收入：拒付处理费。 */
    public static String disputeFeeRevenue(String currency) {
        return "R-DISPUTE:" + currency;
    }

    /** 收入：汇兑点差收益。 */
    public static String fxSpreadRevenue(String currency) {
        return "R-FX-SPREAD:" + currency;
    }

    /** 按编码前缀推断科目类型，A- 资产、L- 负债、R- 收入，其余按费用处理。 */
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