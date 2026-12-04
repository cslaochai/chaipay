package com.corridor.payment.dto;

import com.corridor.payment.PaymentAttempt;
import com.corridor.payment.PaymentIntent;
import com.corridor.payment.Refund;

import java.util.List;

public record PaymentDetail(PaymentIntent intent, List<PaymentAttempt> attempts, List<Refund> refunds) {
}
