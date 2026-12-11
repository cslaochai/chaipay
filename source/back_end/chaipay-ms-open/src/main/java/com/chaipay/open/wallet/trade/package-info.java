/**
 * 财付宝钱包 · 交易：收银台下单、关单、退款、渠道回调与通知任务。
 *
 * <p>入口分三个方向，别混：
 * <ul>
 *   <li>商户服务器下单 —— /openapi/chaipay/**，验签，在 gateway 包</li>
 *   <li>渠道异步回调 —— /api/chaipay/notify，白名单，{@code ChaipayNotifyController}</li>
 *   <li>运营台代客操作 —— /api/chaipay/**，JWT + 权限点，{@code ChaipayController}</li>
 * </ul>
 *
 * <p>表：chaipay_trade / chaipay_refund / chaipay_notify_task。
 */
package com.chaipay.open.wallet.trade;
