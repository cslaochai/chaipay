package com.chaipay.spi.counterparty;

/**
 * 跨境报文通道：SWIFT（gpi，UETR 可追踪）与 CIPS（人民币跨境），承接大额与 B2B 汇款。
 */
public interface CrossBorderMessagePort {

    /** 发一笔跨境汇款，返回 UETR。 */
    String send(RemitOrder order);

    /** 按 UETR 追踪状态。 */
    RemitStatus track(String uetr);

    record RemitOrder(String network, String debtorAccountNo, String creditorIban, String creditorBic,
                      long amountMinor, String currency, String purposeCode, String remittanceInfo) {
    }

    record RemitStatus(String uetr, String status, String reason) {
    }
}
