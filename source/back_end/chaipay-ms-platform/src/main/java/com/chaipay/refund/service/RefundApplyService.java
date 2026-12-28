package com.chaipay.refund.service;

import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.approval.service.ApprovalService;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.fx.support.CurrencyMeta;
import com.chaipay.fx.support.FxRateProvider;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.payment.vo.PaymentDetailVO;
import com.chaipay.refund.dto.RefundApplyDTO;
import com.chaipay.refund.vo.RefundApplyVO;
import com.chaipay.support.entity.SupportTicket;
import com.chaipay.support.service.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 代客退款申请：客服/运营替商户发起退款的唯一入口。
 *
 * <p>为什么平台能退：钱不是平台的，分录是「借 商户待结算、贷 渠道应收」，
 * 退的是商户自己的待结算余额，平台只是执行方。所以这里要做的是三件事——
 * 一是要有依据（挂客服工单），二是要有上限（不能超过可退余额，待复核的单也占额度），
 * 三是大额必须双人复核（超过复核线转资金复核岗，批了才出账）。
 */
@Service
public class RefundApplyService {

    private static final Logger log = LoggerFactory.getLogger(RefundApplyService.class);

    private final PaymentService payments;
    private final TicketService tickets;
    private final ApprovalService approvals;
    private final FxRateProvider rates;
    private final RefundEligibilityGuard eligibility;

    /** 单笔折人民币达到该金额（元）转资金复核；填 0 表示全部复核，填负数表示全部免复核。 */
    private final long approveCny;

    public RefundApplyService(PaymentService payments, TicketService tickets,
                              ApprovalService approvals, FxRateProvider rates,
                              RefundEligibilityGuard eligibility,
                              @Value("${chaipay.refund.approve-cny:5000}") long approveCny) {
        this.payments = payments;
        this.tickets = tickets;
        this.approvals = approvals;
        this.rates = rates;
        this.eligibility = eligibility;
        this.approveCny = approveCny;
    }

    /**
     * 提交代客退款：额度内直接出账，超过复核线的落一张待执行退款单并转审批。
     *
     * @param form     申请表单
     * @param operator 当前登录人
     * @return 退款单号与去向
     */
    @Transactional
    public RefundApplyVO apply(RefundApplyDTO form, String operator) {
        // 资金边界：分账未回退、拒付在途都不放行，且必须在任何退款单落库前执行
        eligibility.assertRefundable(form.intentNo());
        PaymentDetailVO detail = payments.detail(form.intentNo());
        PaymentIntent intent = detail.intent();
        requireRefundable(intent, detail, form.amountMinor());
        SupportTicket ticket = requireTicket(form.ticketNo(), intent.getMerchantNo());

        boolean needApproval = exceedsThreshold(form.amountMinor(), intent.getCurrency());
        Refund refund = payments.createPendingRefund(form.intentNo(), form.amountMinor(),
                form.reason(), ticket.getTicketNo(), operator);

        if (needApproval) {
            ApprovalTicket approval = approvals.submit(Enums.ApprovalBizType.REFUND,
                    refund.getRefundNo(), form.reason(), operator);
            log.info("operator refund pending approval refundNo={} approvalNo={} intent={} amount={} {} by={}",
                    refund.getRefundNo(), approval.getTicketNo(), form.intentNo(),
                    form.amountMinor(), intent.getCurrency(), operator);
            return new RefundApplyVO(refund.getRefundNo(), Enums.RefundStatus.CREATED.name(), true,
                    approval.getTicketNo(), "已提交资金复核，复核通过后出账");
        }

        payments.executePendingRefund(refund.getRefundNo(), null);
        log.info("operator refund done refundNo={} intent={} amount={} {} ticket={} by={}",
                refund.getRefundNo(), form.intentNo(), form.amountMinor(), intent.getCurrency(),
                ticket.getTicketNo(), operator);
        return new RefundApplyVO(refund.getRefundNo(), Enums.RefundStatus.SUCCEEDED.name(), false,
                null, "退款已完成");
    }

    /* ---------------- 内部 ---------------- */

    /**
     * 可退余额：已退 + 已挂起（待复核）都要占额度，不能用 intent 上的已退金额单独算。
     */
    private void requireRefundable(PaymentIntent intent, PaymentDetailVO detail, long amountMinor) {
        if (intent.getStatus() != Enums.PaymentStatus.CAPTURED
                && intent.getStatus() != Enums.PaymentStatus.PARTIALLY_REFUNDED) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不可退款：" + intent.getStatus());
        }
        long pending = detail.refunds() == null ? 0L : detail.refunds().stream()
                .filter(r -> r.getStatus() == Enums.RefundStatus.CREATED)
                .mapToLong(Refund::getAmountMinor)
                .sum();
        long remaining = intent.getAmountMinor() - intent.getRefundedAmountMinor() - pending;
        if (amountMinor <= 0 || amountMinor > remaining) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "退款金额需大于 0 且不超过可退余额：" + remaining + " " + intent.getCurrency());
        }
    }

    /**
     * 工单是这笔退款的依据：必须存在、没归档、且（若挂了商户）就是这家商户的单。
     */
    private SupportTicket requireTicket(String ticketNo, String merchantNo) {
        SupportTicket ticket = tickets.find(ticketNo.trim());
        if (ticket.getStatus() == Enums.TicketStatus.CLOSED) {
            throw new BizException(HttpStatus.BAD_REQUEST, "工单已归档，不能作为退款依据：" + ticketNo);
        }
        String ticketMerchant = ticket.getMerchantNo();
        if (ticketMerchant != null && !ticketMerchant.isBlank() && !ticketMerchant.equals(merchantNo)) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "工单 " + ticketNo + " 属于商户 " + ticketMerchant + "，与这笔交易的商户不一致");
        }
        return ticket;
    }

    /**
     * 是否超复核线：按申请时点的中间价折人民币，汇率取不到的币种一律按超线处理（进复核，不冒险）。
     */
    private boolean exceedsThreshold(long amountMinor, String currency) {
        if (approveCny < 0) {
            return false;
        }
        if (approveCny == 0) {
            return true;
        }
        long cnyMinor = toCnyMinor(amountMinor, currency);
        return cnyMinor >= approveCny * 100;
    }

    /** 交易币种金额折成人民币最小单位；币种不在汇率表里返回 Long.MAX_VALUE。 */
    private long toCnyMinor(long amountMinor, String currency) {
        if (currency == null || !rates.supports(currency)) {
            return Long.MAX_VALUE;
        }
        BigDecimal major = BigDecimal.valueOf(amountMinor)
                .movePointLeft(CurrencyMeta.decimals(currency));
        BigDecimal rate = rates.midRate(currency, "CNY");
        return major.multiply(rate).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
