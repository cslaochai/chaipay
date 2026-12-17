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
     * <p>结果要分开说，不能只有一个 boolean：退避窗口内「本轮不投」和「真投失败了」是两件事，
     * 混成一种会让重试次数被空转刷满，事件还没真正试几次就被判死。
     *
     * @param event 待投递事件
     * @return 投递结果
     */
    Delivery dispatch(OutboxEvent event);

    /** 单次投递的结果。 */
    enum Delivery {
        /** 已送达，或商户未配置回调、无需送达 */
        SENT,
        /** 真投了一次但失败了，等中继下一轮按退避重试 */
        RETRY,
        /** 还在退避窗口内，本轮什么都没做，不计重试次数 */
        DEFER
    }
}