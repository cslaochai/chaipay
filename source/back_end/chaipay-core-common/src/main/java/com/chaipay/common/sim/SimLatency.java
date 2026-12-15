package com.chaipay.common.sim;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 仿真链路耗时。
 *
 * <p>真实收单每一段都要等：风控引擎算分、外汇报价、发卡行授权、记账落库，
 * 银行通道还要等清算所回执，全链路通常 2~4 秒，跨境加换汇到 5 秒开外。
 * 演示环境如果整条链路 100 毫秒跑完，时间轴上所有节点都挤在同一秒，
 * 看不出「卡在哪一段」，也讲不出「授权等了几秒」。
 *
 * <p>所以这里给每段压一段时间，落在 {@code chaipay.sim.*} 配置里，可随时关掉：
 * 关掉等于本地压测模式，开着手感等于真实网关。等待只影响本进程的请求线程，
 * 不改任何业务结论——决策、金额、状态全部照旧。
 */
@ConfigurationProperties(prefix = "chaipay.sim")
public class SimLatency {

    private static final Logger log = LoggerFactory.getLogger(SimLatency.class);

    /** 总开关：压测或批量灌数时置 false，链路立刻回到毫秒级 */
    private boolean enabled = true;

    /** 风控评分：规则引擎逐条求值 + 名单筛查 */
    private int riskMinMs = 180;
    private int riskMaxMs = 520;

    /** 锁汇报价：询价、算点差、落报价单 */
    private int fxMinMs = 90;
    private int fxMaxMs = 280;

    /** 通道授权：发卡行/钱包/银行受理的往返 */
    private int authMinMs = 1200;
    private int authMaxMs = 2800;

    /** 请款记账：生成分录、写账本、落申报 */
    private int captureMinMs = 150;
    private int captureMaxMs = 420;

    /** 风控评估阶段的等待。 */
    public void risk() {
        pause(riskMinMs, riskMaxMs, "风控");
    }

    /** 锁汇报价阶段的等待。 */
    public void fx() {
        pause(fxMinMs, fxMaxMs, "锁汇");
    }

    /** 通道授权阶段的等待，模拟上游往返。 */
    public void auth() {
        pause(authMinMs, authMaxMs, "通道授权");
    }

    /** 请款记账阶段的等待。 */
    public void capture() {
        pause(captureMinMs, captureMaxMs, "请款入账");
    }

    /**
     * 按区间随机停顿。中断就地复位中断位，不把异常抛给业务。
     *
     * @param minMs 最短毫秒
     * @param maxMs 最长毫秒
     * @param stage 段落名，仅用于日志
     */
    private void pause(int minMs, int maxMs, String stage) {
        if (!enabled || maxMs <= 0) {
            return;
        }
        int low = Math.max(0, Math.min(minMs, maxMs));
        int high = Math.max(low, maxMs);
        int ms = low == high ? low : ThreadLocalRandom.current().nextInt(low, high + 1);
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
            log.debug("sim latency stage={} sleep={}ms", stage, ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getRiskMinMs() {
        return riskMinMs;
    }

    public void setRiskMinMs(int riskMinMs) {
        this.riskMinMs = riskMinMs;
    }

    public int getRiskMaxMs() {
        return riskMaxMs;
    }

    public void setRiskMaxMs(int riskMaxMs) {
        this.riskMaxMs = riskMaxMs;
    }

    public int getFxMinMs() {
        return fxMinMs;
    }

    public void setFxMinMs(int fxMinMs) {
        this.fxMinMs = fxMinMs;
    }

    public int getFxMaxMs() {
        return fxMaxMs;
    }

    public void setFxMaxMs(int fxMaxMs) {
        this.fxMaxMs = fxMaxMs;
    }

    public int getAuthMinMs() {
        return authMinMs;
    }

    public void setAuthMinMs(int authMinMs) {
        this.authMinMs = authMinMs;
    }

    public int getAuthMaxMs() {
        return authMaxMs;
    }

    public void setAuthMaxMs(int authMaxMs) {
        this.authMaxMs = authMaxMs;
    }

    public int getCaptureMinMs() {
        return captureMinMs;
    }

    public void setCaptureMinMs(int captureMinMs) {
        this.captureMinMs = captureMinMs;
    }

    public int getCaptureMaxMs() {
        return captureMaxMs;
    }

    public void setCaptureMaxMs(int captureMaxMs) {
        this.captureMaxMs = captureMaxMs;
    }
}
