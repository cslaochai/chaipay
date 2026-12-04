package com.corridor.channel.adapter;

public record ChannelResponse(boolean approved, boolean requires3ds, boolean timeout,
                              String declineCode, String channelRef, String rawMessage) {

    public static ChannelResponse approved(String channelRef) {
        return new ChannelResponse(true, false, false, null, channelRef, "approved");
    }

    public static ChannelResponse declined(String code, String message) {
        return new ChannelResponse(false, false, false, code, null, message);
    }

    public static ChannelResponse timeout(String message) {
        return new ChannelResponse(false, false, true, "TIMEOUT", null, message);
    }

    public static ChannelResponse threeDs(String channelRef) {
        return new ChannelResponse(false, true, false, "3DS_REQUIRED", channelRef, "requires 3ds");
    }
}
