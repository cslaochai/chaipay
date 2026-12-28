package com.chaipay.spi;

/**
 * 退款资格守卫端口：支付核心在放款前问一句「这笔交易现在能不能退」。
 *
 * <p>放在 core-spi 是因为 ms-payment 不能反向依赖 ms-settlement / ms-dispute，
 * 而分账与拒付状态掌握在这两个域；由 platform 侧的实现注入进来，
 * 保证代客退款、商户自主退款、开放网关退款、复核执行等所有入口走同一道资金边界。
 */
public interface RefundEligibilityPort {

    /**
     * 校验原交易是否允许退款，不允许时抛业务异常并说明原因。
     *
     * @param intentNo 原支付意图号
     */
    void assertRefundable(String intentNo);
}
