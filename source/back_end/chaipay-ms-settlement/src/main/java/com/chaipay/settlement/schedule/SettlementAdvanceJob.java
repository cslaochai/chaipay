package com.chaipay.settlement.schedule;

import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.repository.SettlementBatchRepository;
import com.chaipay.settlement.service.SettlementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 清算批次推进：把停在中间态的批次继续往前推。
 *
 * <p>跑批时银行没回、网络抖一下，批次就会停在 CONFIRMED 或 BANK_CREDITED；
 * 这里每 5 秒扫一遍在途批次，一次只推 50 批，避免把银行接口打满。
 */
@Component
public class SettlementAdvanceJob {

    private static final Logger log = LoggerFactory.getLogger(SettlementAdvanceJob.class);

    private final SettlementBatchRepository batches;
    private final SettlementService settlementService;

    public SettlementAdvanceJob(SettlementBatchRepository batches, SettlementService settlementService) {
        this.batches = batches;
        this.settlementService = settlementService;
    }

    /** 推进在途批次：单批失败不影响其他批次。 */
    @Scheduled(fixedDelay = 5000, initialDelay = 20000)
    public void advance() {
        List<SettlementBatch> inFlight = batches.findInFlight(50);
        if (inFlight.isEmpty()) {
            return;
        }
        for (SettlementBatch batch : inFlight) {
            try {
                settlementService.advance(batch.getBatchNo());
            } catch (RuntimeException e) {
                log.warn("settlement advance failed batchNo={} status={} reason={}",
                        batch.getBatchNo(), batch.getStatus(), e.getMessage());
            }
        }
        log.info("settlement advance tick: {} 批在途已处理", inFlight.size());
    }
}