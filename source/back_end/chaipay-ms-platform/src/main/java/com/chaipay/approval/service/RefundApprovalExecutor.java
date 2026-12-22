package com.chaipay.approval.service;

import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.repository.RefundRepository;
import com.chaipay.payment.service.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 代客退款的审批执行器：申请时退款单已落库挂成 CREATED，复核通过才真正出账。
 *
 * <p>审批人看的是申请那一刻的单子（金额、原因、客服工单号都在退款单上），
 * 批的时候回查一遍状态，避免「同一张退款单被批两次」或「单子已被撤回还在批」。
 */
@Component
public class RefundApprovalExecutor implements ApprovalExecutor {

    private final PaymentService payments;
    private final RefundRepository refunds;

    public RefundApprovalExecutor(PaymentService payments, RefundRepository refunds) {
        this.payments = payments;
        this.refunds = refunds;
    }

    @Override
    public Enums.ApprovalBizType bizType() {
        return Enums.ApprovalBizType.REFUND;
    }

    /** 退款审批权在资金复核岗，客服与运营只有发起权，不能自己批自己。 */
    @Override
    public String approvePerm() {
        return "refund:approve";
    }

    @Override
    public ApprovalTicket build(SubmitCommand command) {
        Refund refund = refunds.findByRefundNo(command.bizNo());
        if (refund == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "退款单不存在：" + command.bizNo());
        }
        if (refund.getStatus() != Enums.RefundStatus.CREATED) {
            throw new BizException(HttpStatus.BAD_REQUEST, "该退款单不在待复核状态：" + refund.getStatus());
        }
        ApprovalTicket ticket = new ApprovalTicket();
        ticket.setBizType(bizType());
        ticket.setBizNo(refund.getRefundNo());
        ticket.setTitle("代客退款 · " + refund.getMerchantNo() + " · " + refund.getRefundNo());
        ticket.setAmountMinor(refund.getAmountMinor());
        ticket.setCurrency(refund.getCurrency());
        return ticket;
    }

    @Override
    public void execute(ApprovalTicket ticket, String approver) {
        payments.executePendingRefund(ticket.getBizNo(), approver);
    }

    @Override
    public void onAbort(ApprovalTicket ticket, String why) {
        payments.abortPendingRefund(ticket.getBizNo(), why);
    }
}
