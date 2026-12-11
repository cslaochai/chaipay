package com.chaipay.open.wallet.trade.vo;

import java.time.LocalDateTime;

/**
 * 给控制台看的交易视图。qrCode 与 cashierUrl 是两回事：
 * 前者是画二维码的码串（真实环境给收银台渲染），后者是本项目模拟买家付款的页面。
 */
public record ChaipayTradeVO(String intentNo,
                             String tradeNo,
                             String status,
                             long amountMinor,
                             long refundedAmountMinor,
                             String currency,
                             String qrCode,
                             String cashierUrl,
                             String intentStatus,
                             String buyerId,
                             LocalDateTime paidAt,
                             LocalDateTime createdAt) {
}
