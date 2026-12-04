package com.corridor.spi;

/**
 * 支付产品对外的扩展契约（SPI）。
 *
 * <p>放在 core-spi 而不是支付模块里，是为了让「支付产品」这类模块（chaipay）不必依赖
 * 支付核心的内部类型：产品侧只认「建一笔待付单、确认收款、关单、退款、查状态」这五个动作，
 * 具体怎么记费用、怎么落分录、状态机怎么走，全在支付核心实现里。
 *
 * <p>依赖方向因此是：chaipay -> core-spi <- payment。支付核心不会反过来认识任何产品。
 */
public interface PaymentProductPort {

    /**
     * 建一笔「等买家付」的单：不走通用路由，直接指定通道，状态停在 AUTHORIZING。
     */
    IntentView createPending(CreatePendingCommand command);

    /**
     * 产品侧确认钱已到账。金额必须与建单金额逐分相等，不等即拒 —— 到账金额是产品侧给的，
     * 不能拿来当准；准是本地建单时锁定的那个数。
     */
    IntentView confirmPaid(String intentNo, String channelRef, long paidAmountMinor);

    /**
     * 关单：本地置已取消，产品侧负责把渠道那边的单一起关掉。
     */
    IntentView cancel(String intentNo);

    /**
     * 退款：入参是交易币种的最小单位。部分退款由支付核心按比例冲回手续费。
     */
    IntentView refund(String intentNo, long amountMinor, String reason);

    /**
     * 只读快照，给产品侧做幂等判断与前端展示。
     */
    IntentView view(String intentNo);

    record CreatePendingCommand(String merchantNo,
                                 String orderNo,
                                 long amountMinor,
                                 String currency,
                                 String country,
                                 String channelCode,
                                 String paymentMethod) {
    }

    record IntentView(String intentNo,
                      String status,
                      long amountMinor,
                      long refundedAmountMinor,
                      String currency,
                      String channelCode) {
    }
}
