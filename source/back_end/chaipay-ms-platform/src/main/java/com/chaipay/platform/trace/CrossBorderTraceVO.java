package com.chaipay.platform.trace;

import com.chaipay.payment.entity.PaymentIntent;

import java.util.List;
import java.util.Map;

/**
 * 一笔交易的全链路视图：受理、风控、锁汇、通道、请款、清算、出款七段。
 *
 * <p>七段分别落在五张表上（payment_intent / payment_attempt / fx_quote /
 * settlement_item+batch / settlement_payout），任何一页单独看都只能看到一段。
 * 这个视图按一笔单把它们串成时间轴，是排查「钱卡在哪一段」和对外讲链路的主入口。
 *
 * @param intent 支付单主单，前端直接取金额、币种、结算币种、状态
 * @param nodes  链路节点，按下单时间正序
 */
public record CrossBorderTraceVO(PaymentIntent intent, List<Node> nodes) {

    /**
     * 链路节点。
     *
     * @param stage       段落标识：CREATE / RISK / FX / CHANNEL / CAPTURE / SETTLEMENT / PAYOUT
     * @param title       中文标题，直接展示
     * @param status      该段的真实状态，取自各段自己的状态枚举，不另造口径
     * @param at          发生时间，yyyy-MM-dd HH:mm:ss
     * @param detail      一句话说明，可直接读
     * @param amountMinor 该段涉及金额的最小单位，可空
     * @param currency    金额币种，可空
     * @param extra       该段附加信息（通道号、报价单号、批次号、回执号等）
     * @param elapsedMs   距上一段的时间差，毫秒；首段为 0。时间轴上用它说明「这段等了多久」
     */
    public record Node(String stage, String title, String status, String at, String detail,
                       Long amountMinor, String currency, Map<String, String> extra, Long elapsedMs) {
    }
}
