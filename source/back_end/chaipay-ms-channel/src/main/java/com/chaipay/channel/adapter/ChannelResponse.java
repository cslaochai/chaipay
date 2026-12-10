package com.chaipay.channel.adapter;

/**
 * 渠道应答：把各渠道五花八门的返回收敛成四种结果——成功、拒绝、超时未知、需 3DS。
 *
 * @param approved     是否授权成功
 * @param requires3ds  是否需要走 3DS 验证
 * @param timeout      是否超时且结果未知（需要后续查询或对账兜底）
 * @param declineCode  拒绝码，渠道原始码原样保留用于排障
 * @param channelRef   渠道侧流水号/回执号
 * @param rawMessage   渠道原始描述
 */
public record ChannelResponse(boolean approved, boolean requires3ds, boolean timeout,
                              String declineCode, String channelRef, String rawMessage) {

    /** 授权成功。 */
    public static ChannelResponse approved(String channelRef) {
        return new ChannelResponse(true, false, false, null, channelRef, "approved");
    }

    /** 明确拒绝，带渠道拒绝码。 */
    public static ChannelResponse declined(String code, String message) {
        return new ChannelResponse(false, false, false, code, null, message);
    }

    /** 超时且结果未知：不能当失败处理，必须查询或对账确认。 */
    public static ChannelResponse timeout(String message) {
        return new ChannelResponse(false, false, true, "TIMEOUT", null, message);
    }

    /** 需要 3DS 验证，等待商户端确认后回调。 */
    public static ChannelResponse threeDs(String channelRef) {
        return new ChannelResponse(false, true, false, "3DS_REQUIRED", channelRef, "requires 3ds");
    }
}