package com.chaipay.spi.counterparty;

import java.time.LocalDate;
import java.util.List;

/**
 * 电子钱包（支付宝国际、微信跨境、GrabPay、TrueMoney 等）：预下单换跳转链接或扣款令牌，账单按日同步。
 */
public interface WalletProviderPort {

    /** 预下单或直接扣款。 */
    ChargeResult charge(ChargeRequest request);

    /** 原路退回。 */
    RefundResult refund(String providerTradeNo, long amountMinor, String reason);

    /** 拉账单，用于对账与手续费核对。 */
    List<BillLine> pullBill(String provider, LocalDate billDate);

    record ChargeRequest(String merchantNo, String provider, String method, long amountMinor,
                         String currency, String buyerRef, String returnUrl) {
    }

    record ChargeResult(String providerTradeNo, String status, String payUrl) {
    }

    record RefundResult(String providerRefundNo, String status) {
    }

    record BillLine(String providerTradeNo, long amountMinor, long feeMinor, String status) {
    }
}
