package com.corridor.channel.adapter;

public record ChannelRequest(String attemptNo, String intentNo, String merchantNo,
                             long amountMinor, String currency, String country,
                             String paymentMethod, String cardBin, String merchantName) {
}
