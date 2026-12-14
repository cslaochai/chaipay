package com.chaipay.settlement.subscription.schedule;

import com.chaipay.settlement.subscription.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 订阅扣款任务：每 60 秒扫一次到期授权。
 *
 * <p>真实系统按日批量（凌晨跑批），演示环境用分钟级便于观察；
 * 扣款成功会按周期顺延下次时间，失败次日重试。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SubscriptionBillingJob {

    private final SubscriptionService service;

    /** 启动 30 秒后开始，之后每 60 秒一批。 */
    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void bill() {
        try {
            service.billDue(100);
        } catch (RuntimeException e) {
            log.warn("subscription billing failed: {}", e.getMessage());
        }
    }
}