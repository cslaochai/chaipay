package com.chaipay.channel.adapter;

import com.chaipay.channel.entity.Channel;
import com.chaipay.common.exception.BizException;
import org.springframework.http.HttpStatus;

/**
 * 渠道适配层：路由只认「通道编码 + 币种 + 国家」，具体报文、签名、错误码翻译全在这里。
 * 换渠道不动业务代码，这就是把 SDK 隔离出去的价值。
 */
public interface ChannelAdapter {

    /** 判断本适配器是否负责该通道（一般按 channel.type + code 前缀）。 */
    boolean supports(Channel channel);

    /** 发起授权：返回渠道的标准化结果，超时与 3DS 由适配器翻译成统一状态。 */
    ChannelResponse authorize(Channel channel, ChannelRequest request);

    /**
     * 预授权：只冻结额度，不实际扣款，等 {@link #capture} 才动资金。
     *
     * <p>默认委托 {@link #authorize}，即「授权即扣款」的通道。卡收单必须单独实现，
     * 否则商户开 MANUAL 模式时，发卡行已经把钱扣走，平台却停在授权态等手动请款。
     *
     * @param channel 通道配置
     * @param request 授权请求
     * @return 标准化结果
     */
    default ChannelResponse preAuthorize(Channel channel, ChannelRequest request) {
        return authorize(channel, request);
    }

    /** 适配器元信息，用于后台展示与排障。 */
    ChannelAdapterMeta meta();

    /**
     * 是否支持「持卡人提交挑战口令」完成 3DS。
     *
     * <p>不支持的老适配器仍走 confirm-3ds（重发一次授权）；支持的必须走 3ds/complete，
     * 因为重发授权在真实发卡行那里就是第二笔交易。
     */
    default boolean supports3dsCompletion() {
        return false;
    }

    /**
     * 提交 3DS 挑战口令并拿最终授权结果。
     *
     * @param channel     通道配置
     * @param request     原授权请求（重放用）
     * @param threeDsRef  授权时返回的 3DS 引用串，格式由各适配器自定
     * @param otp         持卡人输入的挑战口令
     * @return 标准化结果
     */
    default ChannelResponse complete3ds(Channel channel, ChannelRequest request, String threeDsRef, String otp) {
        throw new BizException(HttpStatus.BAD_REQUEST, "通道 " + channel.getCode() + " 不支持 3DS 口令回填");
    }

    /**
     * 请款：授权成功后向渠道确认扣款。
     *
     * <p>默认直接成功——钱包、转账类通道授权即扣款，没有独立的请款动作。
     * 卡收单必须实现：平台记了应收而渠道仍停在授权态，日终清算必然对不上。
     *
     * @param channel    通道配置
     * @param request    原授权请求（重放金额与币种）
     * @param channelRef 授权时返回的渠道流水号
     * @return 标准化结果
     */
    default ChannelResponse capture(Channel channel, ChannelRequest request, String channelRef) {
        return ChannelResponse.approved(channelRef);
    }

    /**
     * 撤销：释放未请款的授权额度。
     *
     * <p>默认直接成功，理由同上；卡收单必须实现，否则发卡行额度一直挂在持卡人账上。
     *
     * @param channel    通道配置
     * @param channelRef 授权流水号
     * @return 标准化结果
     */
    default ChannelResponse voidAuth(Channel channel, String channelRef) {
        return ChannelResponse.approved(channelRef);
    }
}