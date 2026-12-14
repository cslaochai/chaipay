package com.chaipay.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.settlement.service.ReconService;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import java.util.List;

/**
 * 业务指标注册：在 JVM 指标之外，把「运营真正会盯的数」暴露给 Prometheus。
 *
 * <p>三条线：对账未处理差错（服务质量）、未结案拒付（资金风险）、账本是否平（正确性底线）。
 * 前两条走高要人处理，第三条一旦为 0 就是 P0——账不平，别的指标都没意义。
 */
@Configuration
public class PrometheusGauges {

    private final MeterRegistry registry;
    private final ReconService reconService;
    private final DisputeRepository disputes;
    private final LedgerService ledgerService;

    public PrometheusGauges(MeterRegistry registry, ReconService reconService,
                            DisputeRepository disputes, LedgerService ledgerService) {
        this.registry = registry;
        this.reconService = reconService;
        this.disputes = disputes;
        this.ledgerService = ledgerService;
    }

    /** 注册三个业务 Gauge，抓取时实时取值。 */
    @PostConstruct
    public void register() {
        Gauge.builder("chaipay_recon_open_exceptions", reconService, ReconService::openExceptionCount)
                .description("尚未处理的对账差错笔数")
                .register(registry);

        Gauge.builder("chaipay_disputes_open", disputes, d -> {
                    Long total = d.selectCount(Wrappers.<Dispute>lambdaQuery()
                            .in(Dispute::getStatus, List.of("WARNING", "CHARGEBACK_OPENED", "EVIDENCE_SUBMITTED")));
                    return total == null ? 0 : total;
                })
                .description("未结案的拒付数量")
                .register(registry);

        Gauge.builder("chaipay_ledger_balanced", ledgerService,
                        s -> s.trialBalance().stream().allMatch(LedgerService.TrialBalanceRow::balanced) ? 1 : 0)
                .description("所有币种借贷是否平衡，1 平衡 / 0 不平")
                .register(registry);
    }
}