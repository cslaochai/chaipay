package com.chaipay.support.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.support.dto.TicketCreateDTO;
import com.chaipay.support.dto.TicketReplyDTO;
import com.chaipay.support.dto.TicketResolveDTO;
import com.chaipay.support.entity.SupportTicket;
import com.chaipay.support.entity.TicketMessage;
import com.chaipay.support.service.TicketService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 客服工单接口。
 */
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    /**
     * 工单列表。
     *
     * @param status  状态，可空
     * @param keyword 关键字，可空
     * @return 工单
     */
    @GetMapping
    @PreAuthorize("hasAuthority('ticket:view')")
    public ApiResult<List<SupportTicket>> list(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword) {
        return ApiResult.ok(ticketService.list(status, keyword));
    }

    /**
     * 工单分页：服务端切页，total 是库里符合条件的总条数。
     *
     * @param status   状态，可空
     * @param keyword  工单号/标题/商户号，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('ticket:view')")
    public ApiResult<com.chaipay.common.base.PageResult<SupportTicket>> page(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(ticketService.page(status, keyword, pageNum, pageSize));
    }

    /**
     * 工单详情，含消息流。
     *
     * @param ticketNo 工单号
     * @return 详情
     */
    @GetMapping("/{ticketNo}")
    @PreAuthorize("hasAuthority('ticket:view')")
    public ApiResult<TicketService.Detail> detail(@PathVariable String ticketNo) {
        return ApiResult.ok(ticketService.detail(ticketNo));
    }

    /**
     * 新建工单。
     *
     * @param form           表单
     * @param authentication 当前登录人
     * @return 新工单
     */
    @PostMapping
    @PreAuthorize("hasAuthority('ticket:handle')")
    public ApiResult<SupportTicket> create(@RequestBody TicketCreateDTO form, Authentication authentication) {
        return ApiResult.ok(ticketService.create(form, authentication.getName()));
    }

    /**
     * 受理工单。
     *
     * @param ticketNo       工单号
     * @param authentication 当前登录人
     * @return 更新后的工单
     */
    @PostMapping("/{ticketNo}/accept")
    @PreAuthorize("hasAuthority('ticket:handle')")
    public ApiResult<SupportTicket> accept(@PathVariable String ticketNo, Authentication authentication) {
        return ApiResult.ok(ticketService.accept(ticketNo, authentication.getName()));
    }

    /**
     * 回复工单。
     *
     * @param ticketNo       工单号
     * @param form           回复内容
     * @param authentication 当前登录人
     * @return 消息
     */
    @PostMapping("/{ticketNo}/messages")
    @PreAuthorize("hasAuthority('ticket:handle')")
    public ApiResult<TicketMessage> reply(@PathVariable String ticketNo, @RequestBody TicketReplyDTO form,
                                          Authentication authentication) {
        return ApiResult.ok(ticketService.reply(ticketNo, form.content(), authentication.getName()));
    }

    /**
     * 结单。
     *
     * @param ticketNo       工单号
     * @param form           结论说明
     * @param authentication 当前登录人
     * @return 更新后的工单
     */
    @PostMapping("/{ticketNo}/resolve")
    @PreAuthorize("hasAuthority('ticket:handle')")
    public ApiResult<SupportTicket> resolve(@PathVariable String ticketNo, @RequestBody TicketResolveDTO form,
                                            Authentication authentication) {
        return ApiResult.ok(ticketService.resolve(ticketNo, form.remark(), authentication.getName()));
    }

    /**
     * 归档。
     *
     * @param ticketNo       工单号
     * @param authentication 当前登录人
     * @return 更新后的工单
     */
    @PostMapping("/{ticketNo}/close")
    @PreAuthorize("hasAuthority('ticket:close')")
    public ApiResult<SupportTicket> close(@PathVariable String ticketNo, Authentication authentication) {
        return ApiResult.ok(ticketService.close(ticketNo, authentication.getName()));
    }
}
