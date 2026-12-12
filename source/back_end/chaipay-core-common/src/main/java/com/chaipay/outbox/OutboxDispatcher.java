package com.chaipay.outbox;

/**
 * 外盒事件的投递扩展点。
 *
 * <p>外盒把「事务内要通知外部」变成「事务内落一行事件」，但真正把事件送到商户或消息中间件，
 * 需要一个知道业务语义的实现——它得知道 refNo 是支付单还是退款单、要发给哪个商户、用什么密钥签名。
 * 这些只有业务模块知道，所以放在这里做接口，由业务侧实现，中继只负责调度与状态流转。
 */
public interface OutboxDispatcher {

    /**
     * 是否认领该事件类型。
     *
     * @param eventType 事件类型，如 payment.captured
     * @return true 表示由本实现投递
     */
    boolean handles(String eventType);

    /**
     * 投递一次。
     *
     * @param event 待投递事件
     * @return true 表示本次已处理完（送达或无需送达）；false 表示失败，等中继下一轮重试
     */
    boolean dispatch(OutboxEvent event);
}