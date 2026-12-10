package com.chaipay.spi.counterparty;

/**
 * 出款银行：按本地清算或电汇把结算款付给商户，回单与退票异步回来。
 */
public interface PayoutBankPort {

    /** 提交出款指令。 */
    PayoutAck pay(PayoutOrder order);

    /** 查回单。 */
    PayoutReceipt queryReceipt(String bankRefNo);

    /** 撤回未落地的指令。 */
    void cancel(String bankRefNo);

    record PayoutOrder(String batchNo, String beneficiaryAccountNo, String beneficiaryName,
                       long amountMinor, String currency, String rail, String remark) {
    }

    record PayoutAck(String bankRefNo, String status) {
    }

    record PayoutReceipt(String bankRefNo, String status, long amountMinor, String returnedReason) {
    }
}
