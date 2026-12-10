package com.chaipay.spi.counterparty;

import java.time.LocalDate;

/**
 * 收单行或合作银行：商户报备拿 MID，交易上送，日终清算资金归集到本方备付金户。
 */
public interface AcquirerBankPort {

    /** 商户报备，返回银行侧的 MID。 */
    String registerMerchant(MerchantRegistration registration);

    /** 日终归集，返回净额与手续费。 */
    SettlementResult settleIn(String mid, LocalDate valueDate);

    /** 备付金户可用余额。 */
    long availableBalance(String fundAccountNo);

    record MerchantRegistration(String merchantNo, String merchantName, String mcc, String country,
                                String settleAccountNo) {
    }

    record SettlementResult(String batchNo, long grossMinor, long feeMinor, long netMinor) {
    }
}
