package com.chaipay.payment.vo;

import com.chaipay.payment.entity.PaymentAttempt;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.entity.Refund;

import java.util.List;

/**
 * 支付详情：主单 + 渠道尝试 + 退款记录。
 *
 * @param intent   支付意图主单
 * @param attempts 全部渠道尝试，按时间正序
 * @param refunds  全部退款单，按时间正序
 */
public record PaymentDetailVO(PaymentIntent intent, List<PaymentAttempt> attempts, List<Refund> refunds) {
}
