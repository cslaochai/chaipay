package com.chaipay.support.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.support.dto.TicketCreateDTO;
import com.chaipay.support.entity.SupportTicket;
import com.chaipay.support.entity.TicketMessage;
import com.chaipay.support.mapper.SupportTicketMapper;
import com.chaipay.support.mapper.TicketMessageMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 客服工单：受理 → 处理 → 解决 → 归档，每一步都留消息与时间。
 *
 * <p>工单是「商户和平台之间」的出入口：结算差错、交易异常、合规问询都从这里进，
 * 处理过程沉淀成消息流，关单后仍可回查，不必靠聊天记录找人。
 */
@Service
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    /** 列表摘要长度，与表字段一致 */
    private static final int SUMMARY_MAX = 200;

    private final SupportTicketMapper tickets;
    private final TicketMessageMapper messages;

    public TicketService(SupportTicketMapper tickets, TicketMessageMapper messages) {
        this.tickets = tickets;
        this.messages = messages;
    }

    /**
     * 工单列表：按状态过滤，关键字匹配工单号、标题与商户号。
     *
     * @param status  状态，可空
     * @param keyword 关键字，可空
     * @return 工单，按创建时间倒序
     */
    public List<SupportTicket> list(String status, String keyword) {
        var query = Wrappers.<SupportTicket>lambdaQuery();
        if (status != null && !status.isBlank()) {
            query.eq(SupportTicket::getStatus, parseStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            String key = keyword.trim();
            query.and(w -> w.like(SupportTicket::getTicketNo, key)
                    .or().like(SupportTicket::getTitle, key)
                    .or().like(SupportTicket::getMerchantNo, key));
        }
        query.orderByDesc(SupportTicket::getId);
        return tickets.selectList(query);
    }

    /**
     * 工单分页：条件与总数都下推。
     *
     * @param status   状态，可空
     * @param keyword  关键字，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<SupportTicket> page(String status, String keyword,
                                                                  int pageNum, int pageSize) {
        var query = Wrappers.<SupportTicket>lambdaQuery();
        if (status != null && !status.isBlank()) {
            query.eq(SupportTicket::getStatus, parseStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            String key = keyword.trim();
            query.and(w -> w.like(SupportTicket::getTicketNo, key)
                    .or().like(SupportTicket::getTitle, key)
                    .or().like(SupportTicket::getMerchantNo, key));
        }
        query.orderByDesc(SupportTicket::getId);
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<SupportTicket> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(tickets.selectPage(page, query));
    }

    /**
     * 工单详情：工单头 + 完整消息流。
     *
     * @param ticketNo 工单号
     * @return 详情
     */
    public Detail detail(String ticketNo) {
        SupportTicket ticket = require(ticketNo);
        List<TicketMessage> stream = messages.selectList(Wrappers.<TicketMessage>lambdaQuery()
                .eq(TicketMessage::getTicketNo, ticketNo)
                .orderByAsc(TicketMessage::getId));
        return new Detail(ticket, stream);
    }

    /**
     * 新建工单：首条描述同时落成一条消息。
     *
     * @param form     表单
     * @param operator 创建人
     * @return 新工单
     */
    @Transactional
    public SupportTicket create(TicketCreateDTO form, String operator) {
        if (form == null || form.title() == null || form.title().isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "工单标题不能为空");
        }
        SupportTicket ticket = new SupportTicket();
        ticket.setTicketNo(IdGen.next("TKT"));
        ticket.setMerchantNo(blankToNull(form.merchantNo()));
        ticket.setCategory(parseEnum(Enums.TicketCategory.class, form.category(),
                Enums.TicketCategory.TRADE, "工单分类"));
        ticket.setTitle(form.title().trim());
        ticket.setPriority(parseEnum(Enums.TicketPriority.class, form.priority(),
                Enums.TicketPriority.P2, "优先级"));
        ticket.setStatus(Enums.TicketStatus.OPEN);
        ticket.setSummary(cut(blankToNull(form.content()), SUMMARY_MAX));
        ticket.setCreatedAt(LocalDateTime.now());
        ticket.setUpdatedAt(LocalDateTime.now());
        tickets.insert(ticket);

        String content = blankToNull(form.content());
        if (content != null) {
            appendMessage(ticket.getTicketNo(), operator, content);
        }
        log.info("ticket created no={} title={} merchant={}", ticket.getTicketNo(), ticket.getTitle(),
                ticket.getMerchantNo());
        return ticket;
    }

    /**
     * 受理：待受理 → 处理中，记录处理人。
     *
     * @param ticketNo 工单号
     * @param operator 处理人
     * @return 更新后的工单
     */
    @Transactional
    public SupportTicket accept(String ticketNo, String operator) {
        SupportTicket ticket = require(ticketNo);
        if (ticket.getStatus() != Enums.TicketStatus.OPEN) {
            throw new BizException(HttpStatus.CONFLICT, "只有待受理的工单可以受理，当前状态：" + ticket.getStatus());
        }
        ticket.setStatus(Enums.TicketStatus.PROCESSING);
        ticket.setAssignee(operator);
        ticket.setUpdatedAt(LocalDateTime.now());
        tickets.updateById(ticket);
        log.info("ticket accepted no={} assignee={}", ticketNo, operator);
        return ticket;
    }

    /**
     * 回复：追加一条消息；待受理的工单回复即视为受理。
     *
     * @param ticketNo 工单号
     * @param content  回复内容
     * @param operator 回复人
     * @return 消息
     */
    @Transactional
    public TicketMessage reply(String ticketNo, String content, String operator) {
        SupportTicket ticket = require(ticketNo);
        if (ticket.getStatus() == Enums.TicketStatus.CLOSED) {
            throw new BizException(HttpStatus.CONFLICT, "工单已归档，不能再回复：" + ticketNo);
        }
        String text = blankToNull(content);
        if (text == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, "回复内容不能为空");
        }
        if (ticket.getStatus() == Enums.TicketStatus.OPEN) {
            ticket.setStatus(Enums.TicketStatus.PROCESSING);
            ticket.setAssignee(operator);
        }
        ticket.setSummary(cut(text, SUMMARY_MAX));
        ticket.setUpdatedAt(LocalDateTime.now());
        tickets.updateById(ticket);
        return appendMessage(ticketNo, operator, text);
    }

    /**
     * 解决：处理中 → 已解决，结论写成一条消息留痕。
     *
     * @param ticketNo 工单号
     * @param remark   结论说明，可空
     * @param operator 处理人
     * @return 更新后的工单
     */
    @Transactional
    public SupportTicket resolve(String ticketNo, String remark, String operator) {
        SupportTicket ticket = require(ticketNo);
        if (ticket.getStatus() != Enums.TicketStatus.OPEN
                && ticket.getStatus() != Enums.TicketStatus.PROCESSING) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不能结单：" + ticket.getStatus());
        }
        ticket.setStatus(Enums.TicketStatus.RESOLVED);
        ticket.setResolvedAt(LocalDateTime.now());
        ticket.setAssignee(ticket.getAssignee() == null ? operator : ticket.getAssignee());
        ticket.setUpdatedAt(LocalDateTime.now());
        tickets.updateById(ticket);

        String text = blankToNull(remark);
        appendMessage(ticketNo, operator, text == null ? "工单已解决" : "【结单】" + text);
        log.info("ticket resolved no={} by={}", ticketNo, operator);
        return ticket;
    }

    /**
     * 归档：已解决或待受理的工单直接关闭，关闭后不再接受回复。
     *
     * @param ticketNo 工单号
     * @param operator 操作人
     * @return 更新后的工单
     */
    @Transactional
    public SupportTicket close(String ticketNo, String operator) {
        SupportTicket ticket = require(ticketNo);
        if (ticket.getStatus() == Enums.TicketStatus.CLOSED) {
            throw new BizException(HttpStatus.CONFLICT, "工单已归档：" + ticketNo);
        }
        ticket.setStatus(Enums.TicketStatus.CLOSED);
        ticket.setClosedAt(LocalDateTime.now());
        ticket.setUpdatedAt(LocalDateTime.now());
        tickets.updateById(ticket);
        log.info("ticket closed no={} by={}", ticketNo, operator);
        return ticket;
    }

    /**
     * 按工单号取工单，取不到直接 404。代客退款要拿它核对「这单是不是这家商户的」。
     *
     * @param ticketNo 工单号
     * @return 工单
     */
    public SupportTicket find(String ticketNo) {
        return require(ticketNo);
    }

    /* ---------------- 内部 ---------------- */

    private SupportTicket require(String ticketNo) {
        SupportTicket ticket = tickets.selectOne(Wrappers.<SupportTicket>lambdaQuery()
                .eq(SupportTicket::getTicketNo, ticketNo));
        if (ticket == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "工单不存在：" + ticketNo);
        }
        return ticket;
    }

    private TicketMessage appendMessage(String ticketNo, String sender, String content) {
        TicketMessage message = new TicketMessage();
        message.setMessageNo(IdGen.next("TMS"));
        message.setTicketNo(ticketNo);
        message.setSender(sender);
        message.setContent(content);
        message.setSentAt(LocalDateTime.now());
        message.setCreatedAt(LocalDateTime.now());
        messages.insert(message);
        return message;
    }

    private Enums.TicketStatus parseStatus(String status) {
        try {
            return Enums.TicketStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "非法工单状态：" + status);
        }
    }

    private <E extends Enum<E>> E parseEnum(Class<E> type, String value, E fallback, String label) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "无效的" + label + "：" + value);
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    /** 工单详情：头 + 消息流 */
    public record Detail(SupportTicket ticket, List<TicketMessage> messages) {
    }
}
