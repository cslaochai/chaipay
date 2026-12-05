package com.chaipay.chaipay.dto;

import jakarta.validation.constraints.Min;

public record ChaipayRefundRequest(@Min(1) long amountMinor, String reason) {
}
