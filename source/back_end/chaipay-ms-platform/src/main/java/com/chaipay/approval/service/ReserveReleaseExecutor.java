package com.chaipay.approval.service;

import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.reserve.service.ReserveService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 保证金释放的审批执行器：申请时锁定暂扣单，审批通过才真正释放。
 */
@Component
public class ReserveReleaseExecutor implements ApprovalExecutor {

    private final ReserveService reserveService;

    public ReserveReleaseExecutor(ReserveService reserveService) {
        this.reserveService = reserveService;
    }

    @Override
    public Enums.ApprovalBizType bizType() {
        return Enums.ApprovalBizType.RESERVE_RELEASE;
    }

    @Override
    public String approvePerm() {
        return "risk:approve";
    }

    @Override
    public ApprovalTicket build(SubmitCommand command) {
        ReserveService.HoldRow hold = reserveService.find(command.bizNo());
        if (!"HOLDING".equals(hold.status())) {
            throw new BizException(HttpStatus.BAD_REQUEST, "该暂扣已释放，无需申请：" + hold.holdNo());
        }
        ApprovalTicket ticket = new ApprovalTicket();
        ticket.setBizType(bizType());
        ticket.setBizNo(hold.holdNo());
        ticket.setTitle("保证金释放 · " + hold.merchantName() + " · " + hold.holdNo());
        ticket.setAmountMinor(hold.amountMinor());
        ticket.setCurrency(hold.currency());
        return ticket;
    }

    @Override
    public void execute(ApprovalTicket ticket, String approver) {
        String reason = ticket.getReason() == null || ticket.getReason().isBlank()
                ? "释放审批通过（" + approver + "）" : ticket.getReason();
        reserveService.release(ticket.getBizNo(), reason);
    }
}
