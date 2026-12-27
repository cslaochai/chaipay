package com.chaipay.approval.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.approval.repository.ApprovalTicketRepository;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 审批工单服务：提交、通过、驳回、撤回都在这里流转。
 * 状态机只有一跳：WAIT_APPROVAL → APPROVED / REJECTED / CANCELED，通过后交执行器落地业务。
 */
@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    private final ApprovalTicketRepository tickets;
    private final Map<Enums.ApprovalBizType, ApprovalExecutor> executors = new EnumMap<>(Enums.ApprovalBizType.class);

    public ApprovalService(ApprovalTicketRepository tickets, List<ApprovalExecutor> executorList) {
        this.tickets = tickets;
        for (ApprovalExecutor executor : executorList) {
            this.executors.put(executor.bizType(), executor);
        }
    }

    /**
     * 提交审批：同一单据不允许有两张待审批工单。
     *
     * @param bizType   业务类型
     * @param bizNo     业务单号
     * @param reason    申请原因
     * @param applicant 申请人
     * @return 工单
     */
    @Transactional
    public ApprovalTicket submit(Enums.ApprovalBizType bizType, String bizNo, String reason, String applicant) {
        if (bizNo == null || bizNo.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "业务单号不能为空");
        }
        String no = bizNo.trim();
        if (tickets.findWaiting(bizType, no) != null) {
            throw new BizException(HttpStatus.BAD_REQUEST, "该单据已有待审批工单，请勿重复提交：" + no);
        }
        ApprovalTicket ticket = executor(bizType).build(new SubmitCommand(no, reason, applicant));
        ticket.setTicketNo(IdGen.next("APV"));
        ticket.setStatus(Enums.ApprovalStatus.WAIT_APPROVAL);
        ticket.setApprovePerm(executor(bizType).approvePerm());
        ticket.setApplicant(applicant);
        ticket.setReason(reason == null || reason.isBlank() ? "人工发起" : reason.trim());
        ticket.setCreatedAt(LocalDateTime.now());
        tickets.insert(ticket);
        log.info("approval submitted no={} type={} biz={} applicant={}",
                ticket.getTicketNo(), bizType, no, applicant);
        return ticket;
    }

    /**
     * 审批通过：先执行再落状态，执行失败整单回滚，不会出现「批了但没生效」。
     *
     * @param ticketNo 工单号
     * @param approver 审批人
     * @param remark   审批意见
     * @return 工单
     */
    @Transactional
    public ApprovalTicket approve(String ticketNo, String approver, String remark) {
        ApprovalTicket ticket = requireWaiting(ticketNo);
        requireApprovePerm(ticket);
        if (ticket.getApplicant().equals(approver)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "申请人不能审批自己提交的工单");
        }
        executor(ticket.getBizType()).execute(ticket, approver);
        ticket.setStatus(Enums.ApprovalStatus.APPROVED);
        ticket.setApprover(approver);
        ticket.setApproveRemark(remark == null ? null : remark.trim());
        ticket.setApprovedAt(LocalDateTime.now());
        tickets.updateById(ticket);
        log.info("approval passed no={} type={} biz={} approver={}",
                ticketNo, ticket.getBizType(), ticket.getBizNo(), approver);
        return ticket;
    }

    /**
     * 审批驳回：只改工单状态，业务单据保持原样。
     *
     * @param ticketNo 工单号
     * @param approver 审批人
     * @param remark   驳回原因
     * @return 工单
     */
    @Transactional
    public ApprovalTicket reject(String ticketNo, String approver, String remark) {
        ApprovalTicket ticket = requireWaiting(ticketNo);
        requireApprovePerm(ticket);
        if (ticket.getApplicant().equals(approver)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "申请人不能审批自己提交的工单");
        }
        if (remark == null || remark.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "驳回必须填写原因");
        }
        ticket.setStatus(Enums.ApprovalStatus.REJECTED);
        ticket.setApprover(approver);
        ticket.setApproveRemark(remark.trim());
        ticket.setApprovedAt(LocalDateTime.now());
        tickets.updateById(ticket);
        executor(ticket.getBizType()).onAbort(ticket, remark.trim());
        log.info("approval rejected no={} approver={} remark={}", ticketNo, approver, remark.trim());
        return ticket;
    }

    /**
     * 申请人撤回：批之前可以反悔。
     *
     * @param ticketNo  工单号
     * @param applicant 当前登录人
     * @return 工单
     */
    @Transactional
    public ApprovalTicket cancel(String ticketNo, String applicant) {
        ApprovalTicket ticket = requireWaiting(ticketNo);
        if (!ticket.getApplicant().equals(applicant)) {
            throw new BizException(HttpStatus.FORBIDDEN, "只能撤回自己提交的工单");
        }
        ticket.setStatus(Enums.ApprovalStatus.CANCELED);
        ticket.setApproveRemark("申请人撤回");
        ticket.setApprovedAt(LocalDateTime.now());
        tickets.updateById(ticket);
        executor(ticket.getBizType()).onAbort(ticket, "申请人撤回");
        return ticket;
    }

    /**
     * 系统超时作废：一直没人批、申请人也没撤的单子，由定时任务收掉。
     *
     * <p>只给系统调度用，不校验操作人——它不代替任何人的审批权。
     * 作废走执行器的 onAbort 钩子，业务单据跟着一起释放（如退款单置失败、退回可退额度）。
     *
     * @param ticketNo 工单号
     * @param remark   作废原因，写进审批意见便于倒查
     * @return 工单
     */
    @Transactional
    public ApprovalTicket expire(String ticketNo, String remark) {
        ApprovalTicket ticket = requireWaiting(ticketNo);
        String why = remark == null || remark.isBlank() ? "超时未处理，系统作废" : remark.trim();
        ticket.setStatus(Enums.ApprovalStatus.CANCELED);
        ticket.setApproveRemark(why);
        ticket.setApprovedAt(LocalDateTime.now());
        tickets.updateById(ticket);
        executor(ticket.getBizType()).onAbort(ticket, why);
        log.info("approval expired no={} type={} biz={} why={}", ticketNo, ticket.getBizType(), ticket.getBizNo(), why);
        return ticket;
    }

    /**
     * 某张业务单据当前的待审批工单。
     *
     * @param bizType 业务类型
     * @param bizNo   业务单号
     * @return 工单，没有则 null
     */
    public ApprovalTicket findWaiting(Enums.ApprovalBizType bizType, String bizNo) {
        return tickets.findWaiting(bizType, bizNo);
    }

    /**
     * 工单列表：待审批默认排最前，其次按时间倒序。
     *
     * @param status  状态，可空
     * @param bizType 业务类型，可空
     * @return 工单
     */
    public List<ApprovalTicket> list(String status, String bizType) {
        var query = Wrappers.<ApprovalTicket>lambdaQuery();
        Enums.ApprovalStatus target = parseStatus(status);
        if (target != null) {
            query.eq(ApprovalTicket::getStatus, target);
        }
        if (bizType != null && !bizType.isBlank()) {
            query.eq(ApprovalTicket::getBizType, parseBizType(bizType));
        }
        query.orderByDesc(ApprovalTicket::getId);
        List<ApprovalTicket> result = tickets.selectList(query);
        // 待审批排最前，其余按时间倒序；稳定排序，同组内保持 id 倒序
        result.sort(Comparator.comparingInt(t -> weight(t.getStatus())));
        return result;
    }

    /**
     * 审批工单分页：待审批仍在最前（库里按状态权重排），总数由库统计。
     *
     * @param status   状态，可空
     * @param bizType  业务类型，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<ApprovalTicket> page(String status, String bizType,
                                                                   int pageNum, int pageSize) {
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ApprovalTicket> query =
                Wrappers.query();
        Enums.ApprovalStatus target = parseStatus(status);
        if (target != null) {
            query.eq("status", target.name());
        }
        if (bizType != null && !bizType.isBlank()) {
            query.eq("biz_type", parseBizType(bizType).name());
        }
        query.orderByAsc("FIELD(status,'WAIT_APPROVAL','REJECTED','APPROVED','CANCELED')")
                .orderByDesc("id");
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<ApprovalTicket> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(tickets.selectPage(page, query));
    }

    /** 列表排序权重：待审批 0、驳回 1、通过 2、撤回 3。 */
    private static int weight(Enums.ApprovalStatus status) {        return switch (status) {
            case WAIT_APPROVAL -> 0;
            case REJECTED -> 1;
            case APPROVED -> 2;
            case CANCELED -> 3;
        };
    }

    /** 待审批数量。 */
    public long waitingCount() {
        return tickets.countWaiting();
    }

    /**
     * 头部指标：全量口径，不拿当前页凑数。
     *
     * @param applicant 当前登录人，用于统计「我提交的待批」
     * @return waiting / mineWaiting / approved / rejected
     */
    public java.util.Map<String, Long> stats(String applicant) {
        java.util.Map<String, Long> m = new java.util.LinkedHashMap<>();
        m.put("waiting", tickets.countWaiting());
        m.put("mineWaiting", applicant == null || applicant.isBlank() ? 0L
                : tickets.selectCount(Wrappers.<ApprovalTicket>lambdaQuery()
                        .eq(ApprovalTicket::getStatus, Enums.ApprovalStatus.WAIT_APPROVAL)
                        .eq(ApprovalTicket::getApplicant, applicant)));
        m.put("approved", tickets.selectCount(Wrappers.<ApprovalTicket>lambdaQuery()
                .eq(ApprovalTicket::getStatus, Enums.ApprovalStatus.APPROVED)));
        m.put("rejected", tickets.selectCount(Wrappers.<ApprovalTicket>lambdaQuery()
                .eq(ApprovalTicket::getStatus, Enums.ApprovalStatus.REJECTED)));
        return m;
    }

    /**
     * 某张业务单据的审批历史。
     *
     * @param bizType 业务类型
     * @param bizNo   业务单号
     * @return 工单
     */
    public List<ApprovalTicket> history(String bizType, String bizNo) {
        return tickets.findByBiz(parseBizType(bizType), bizNo);
    }

    /* ---------------- 内部 ---------------- */

    private ApprovalTicket requireWaiting(String ticketNo) {
        ApprovalTicket ticket = tickets.selectOne(Wrappers.<ApprovalTicket>lambdaQuery()
                .eq(ApprovalTicket::getTicketNo, ticketNo));
        if (ticket == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "审批工单不存在：" + ticketNo);
        }
        if (ticket.getStatus() != Enums.ApprovalStatus.WAIT_APPROVAL) {
            throw new BizException(HttpStatus.BAD_REQUEST, "该工单已处理：" + ticketNo);
        }
        return ticket;
    }

    /**
     * 按工单记录的权限码校验审批资格。
     * 粗粒度门禁之外再按单验一次，防止「有审批台但批错业务」。
     */
    private void requireApprovePerm(ApprovalTicket ticket) {
        String perm = ticket.getApprovePerm();
        if (perm == null || perm.isBlank()) {
            return;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean granted = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> perm.equals(a.getAuthority()));
        if (!granted) {
            throw new BizException(HttpStatus.FORBIDDEN, "当前账号不具备该类业务的审批权限：" + perm);
        }
    }

    private ApprovalExecutor executor(Enums.ApprovalBizType bizType) {
        ApprovalExecutor executor = executors.get(bizType);
        if (executor == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, "暂不支持的审批类型：" + bizType);
        }
        return executor;
    }

    private Enums.ApprovalStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return Enums.ApprovalStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "非法工单状态：" + status);
        }
    }

    private Enums.ApprovalBizType parseBizType(String bizType) {
        try {
            return Enums.ApprovalBizType.valueOf(bizType.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "非法审批类型：" + bizType);
        }
    }
}
