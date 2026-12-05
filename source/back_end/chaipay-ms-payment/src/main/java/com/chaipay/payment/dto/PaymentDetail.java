package com.chaipay.payment.dto;

import com.chaipay.payment.PaymentAttempt;
import com.chaipay.payment.PaymentIntent;
import com.chaipay.payment.Refund;

import java.util.List;

public record PaymentDetail(PaymentIntent intent, List<PaymentAttempt> attempts, List<Refund> refunds) {
}
