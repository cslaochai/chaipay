package com.chaipay.spi.counterparty;

/**
 * 第三方反欺诈：设备指纹、IP 情报、代理与团伙识别，只给分与标签，判定仍在本方风控。
 */
public interface DeviceRiskPort {

    /** 评估一次请求的风险信号。 */
    RiskSignal evaluate(RiskQuery query);

    record RiskQuery(String deviceId, String ip, String merchantNo, String buyerRef,
                     String amountMinor) {
    }

    record RiskSignal(double score, java.util.List<String> tags) {
    }
}
