package com.chaipay.refund.job;

import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.approval.service.ApprovalService;
import com.chaipay.common.enums.Enums;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.repository.RefundRepository;
import com.chaipay.payment.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 待复核退款单的超时回收。
 *
 * <p>大额退款先落成 CREATED 等资金复核，这笔钱在复核期间一直占着可退额度。
 * 复核岗忙起来忘了批，商户就退不动下一笔——额度没退、单子还挂着，比直接失败更难受。
 * 所以按小时兜底：超过时限的单子连审批工单一起作废，额度立刻放出来。
 *
 * <p>作废走 {@link ApprovalService#expire}，和人工驳回同一条路，
 * 业务侧的 onAbort 会正常执行，不存在「工单关了、退款单还挂 CREATED」的脏账。
 */
@Component
public class RefundPendingExpireJob {

    private static final Logger log = LoggerFactory.getLogger(RefundPendingExpireJob.class);

    /** 单轮最多处理多少张，避免积压时一口气锁太多行。 */
    private static final int BATCH = 200;

    private final RefundRepository refunds;
    private final ApprovalService approvals;
    private final PaymentService payments;
    private final long expireHours;

    public RefundPendingExpireJob(RefundRepository refunds, ApprovalService approvals,
                                  PaymentService payments,
                                  @Value("${chaipay.refund.pending-expire-hours:24}") long expireHours) {
        this.refunds = refunds;
        this.approvals = approvals;
        this.payments = payments;
        this.expireHours = expireHours;
    }

    /** 每十分钟扫一次，启动后两分钟首扫；时限配成 0 或负数则不扫（保留挂起单，手工处理）。 */
    @Scheduled(initialDelay = 120_000, fixedDelay = 600_000)
    public void sweep() {
        if (expireHours <= 0) {
            return;
        }
        long hours = expireHours;
        LocalDateTime cut = LocalDateTime.now().minusHours(hours);
        List<Refund> stale = refunds.findStaleCreated(cut, BATCH);
        if (stale.isEmpty()) {
            return;
        }
        String why = "超过 " + hours + " 小时未复核，系统作废";
        int done = 0;
        for (Refund refund : stale) {
            try {
                ApprovalTicket waiting = approvals.findWaiting(Enums.ApprovalBizType.REFUND, refund.getRefundNo());
                if (waiting != null) {
                    approvals.expire(waiting.getTicketNo(), why);
                } else {
                    // 工单不在了（被人工清过）也得把单子收掉，否则额度永远挂着
                    payments.abortPendingRefund(refund.getRefundNo(), why);
                }
                done++;
            } catch (RuntimeException e) {
                log.warn("refund pending expire failed refundNo={} err={}", refund.getRefundNo(), e.getMessage());
            }
        }
        log.info("refund pending expire: cut={} found={} voided={}", cut, stale.size(), done);
    }
}
