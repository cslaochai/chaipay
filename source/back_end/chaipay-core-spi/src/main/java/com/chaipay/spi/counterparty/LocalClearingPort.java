package com.chaipay.spi.counterparty;

import java.time.LocalDate;
import java.util.List;

/**
 * 本地清算网络（SEPA、ACH、Faster Payments、PIX、UPI、Boleto、Konbini）：按国家走当地代收，退单异步回来。
 */
public interface LocalClearingPort {

    /** 发起一笔代收，返回端到端号。 */
    CollectionResult submit(CollectionOrder order);

    /** 拉当天的退单通知。 */
    List<ReturnNotice> pullReturns(String rail, LocalDate businessDate);

    record CollectionOrder(String merchantNo, String rail, String mandateRef, long amountMinor,
                           String currency, String debtorRef) {
    }

    record CollectionResult(String endToEndId, String status, String returnCode) {
    }

    record ReturnNotice(String endToEndId, String returnCode, String reason) {
    }
}
