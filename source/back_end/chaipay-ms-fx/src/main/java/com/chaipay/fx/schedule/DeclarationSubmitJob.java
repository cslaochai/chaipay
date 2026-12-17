package com.chaipay.fx.schedule;

import com.chaipay.fx.entity.Declaration;
import com.chaipay.fx.service.DeclarationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 涉外申报代报送：平台代商户申报（declareType=AGENT），商户不需要自己去银行填单。
 *
 * <p>申报单在跨境收款请款成功那一刻落库，状态停在 PENDING；
 * 这里按「先来先报」把积压的申报单推到银行通道，再模拟银行回执把已报送的收口成受理。
 * 之所以留一段静默期（一分钟）才报，是给风控与金额核对留出反悔窗口，
 * 免得刚落库的单子被立刻报出去、回头发现要改还得走更正流程。
 */
@Component
public class DeclarationSubmitJob {

    private static final Logger log = LoggerFactory.getLogger(DeclarationSubmitJob.class);

    /** 每次调度最多推几轮，一轮 500 张，够把历史积压慢慢清掉 */
    private static final int ROUNDS_PER_TICK = 5;

    /** 申报单落库后的静默期，过了才允许报送 */
    private static final long QUIET_SECONDS = 60;

    /** 报送后多久给银行受理回执（模拟，真实通道是 T+1 异步回执） */
    private static final long ACCEPT_AFTER_SECONDS = 300;

    private final DeclarationService declarations;

    public DeclarationSubmitJob(DeclarationService declarations) {
        this.declarations = declarations;
    }

    /** 先报送待报送的，再受理已报送的。 */
    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void run() {
        submitPending();
        acceptSubmitted();
    }

    /** 待报送 → 已报送：静默期内的跳过，等下轮。 */
    private void submitPending() {
        int submitted = 0;
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(QUIET_SECONDS);
        for (int round = 0; round < ROUNDS_PER_TICK; round++) {
            List<Declaration> pending = declarations.pending(500);
            if (pending.isEmpty()) {
                break;
            }
            int done = 0;
            for (Declaration d : pending) {
                if (d.getCreatedAt() == null || d.getCreatedAt().isAfter(cutoff)) {
                    continue;
                }
                try {
                    declarations.submit(d.getDeclarationNo());
                    done++;
                } catch (RuntimeException e) {
                    log.warn("申报报送失败 no={} reason={}", d.getDeclarationNo(), e.getMessage());
                }
            }
            submitted += done;
            // 这一轮一张都没推进（剩下的都在静默期），再取也还是它们
            if (done == 0) {
                break;
            }
        }
        if (submitted > 0) {
            log.info("申报代报送：本轮报送 {} 张", submitted);
        }
    }

    /** 已报送 → 银行已受理：模拟银行回执，把申报闭环。 */
    private void acceptSubmitted() {
        int accepted = 0;
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(ACCEPT_AFTER_SECONDS);
        List<Declaration> submitted = declarations.submitted(500);
        for (Declaration d : submitted) {
            if (d.getSubmittedAt() == null || d.getSubmittedAt().isAfter(cutoff)) {
                continue;
            }
            try {
                declarations.accept(d.getDeclarationNo());
                accepted++;
            } catch (RuntimeException e) {
                log.warn("申报受理失败 no={} reason={}", d.getDeclarationNo(), e.getMessage());
            }
        }
        if (accepted > 0) {
            log.info("申报受理回执：本轮受理 {} 张", accepted);
        }
    }
}
