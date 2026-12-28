package com.chaipay.dispute.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 拒付各阶段时限（天），可配置且带默认值。
 *
 * <p>原来是散落在两个 Service 里的硬编码常量（举证 7 天、调单 7 天…），
 * 卡组织与商户协议不同时限也不同，写死就没法对齐「截止可配」；这里统一收敛，
 * 默认值与改造前一致，保证演示行为不变，同时允许 {@code chaipay.dispute.*-days} 覆盖。
 */
@Component
public class DisputeTiming {

    /** 举证截止天数（DisputeService 开案用）。 */
    @Value("${chaipay.dispute.evidence-days:7}")
    private int evidenceDays = 7;

    /** 调单阶段天数。 */
    @Value("${chaipay.dispute.retrieval-days:7}")
    private int retrievalDays = 7;

    /** 正式拒付阶段天数。 */
    @Value("${chaipay.dispute.chargeback-days:7}")
    private int chargebackDays = 7;

    /** 再请款阶段天数。 */
    @Value("${chaipay.dispute.representment-days:7}")
    private int representmentDays = 7;

    /** 仲裁阶段天数。 */
    @Value("${chaipay.dispute.arbitration-days:30}")
    private int arbitrationDays = 30;

    public int getEvidenceDays() { return evidenceDays; }
    public int getRetrievalDays() { return retrievalDays; }
    public int getChargebackDays() { return chargebackDays; }
    public int getRepresentmentDays() { return representmentDays; }
    public int getArbitrationDays() { return arbitrationDays; }

    public void setEvidenceDays(int v) { this.evidenceDays = v; }
    public void setRetrievalDays(int v) { this.retrievalDays = v; }
    public void setChargebackDays(int v) { this.chargebackDays = v; }
    public void setRepresentmentDays(int v) { this.representmentDays = v; }
    public void setArbitrationDays(int v) { this.arbitrationDays = v; }
}
