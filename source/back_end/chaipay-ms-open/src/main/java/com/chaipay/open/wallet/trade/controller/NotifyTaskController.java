package com.chaipay.open.wallet.trade.controller;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.base.ApiResult;
import com.chaipay.common.exception.BizException;
import com.chaipay.open.wallet.trade.entity.ChaipayNotifyTask;
import com.chaipay.open.wallet.trade.repository.ChaipayNotifyTaskRepository;
import com.chaipay.outbox.OutboxEvent;
import com.chaipay.outbox.OutboxRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 出站通知排查：我们发给商户的回调失败了，运营来这里看任务状态和 outbox 投递情况，再手工重发。
 * 重发只改状态，不让运营去数据库里改行。
 *
 * <p>只管出站方向；渠道推给我们的入站回调在 {@link ChaipayNotifyController}。
 */
@RestController
@RequestMapping("/api/notify")
public class NotifyTaskController {

    private final ChaipayNotifyTaskRepository tasks;
    private final OutboxRepository outbox;

    public NotifyTaskController(ChaipayNotifyTaskRepository tasks, OutboxRepository outbox) {
        this.tasks = tasks;
        this.outbox = outbox;
    }

    /**
     * 商户异步通知任务列表。
     *
     * @param state 任务状态，可空
     * @param limit 返回条数
     * @return 通知任务列表
     */
    @GetMapping("/tasks")
    @PreAuthorize("hasAuthority('notify:view')")
    public ApiResult<List<ChaipayNotifyTask>> tasks(@RequestParam(required = false) String state,
                                                    @RequestParam(defaultValue = "100") int limit) {
        Enums.ChaipayNotifyStatus parsed = null;
        if (state != null && !state.isBlank()) {
            try {
                parsed = Enums.ChaipayNotifyStatus.valueOf(state.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ApiResult.ok(List.of());
            }
        }
        return ApiResult.ok(tasks.findRecent(parsed, Math.max(1, Math.min(500, limit))));
    }

    /**
     * 通知任务分页：服务端切页，total 是库里任务总数。
     *
     * @param state    任务状态，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/tasks/page")
    @PreAuthorize("hasAuthority('notify:view')")
    public ApiResult<com.chaipay.common.base.PageResult<ChaipayNotifyTask>> taskPage(
            @RequestParam(required = false) String state,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        Enums.ChaipayNotifyStatus parsed = null;
        if (state != null && !state.isBlank()) {
            try {
                parsed = Enums.ChaipayNotifyStatus.valueOf(state.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ApiResult.ok(new com.chaipay.common.base.PageResult<>(List.of(), 0, pageNum, pageSize, 0));
            }
        }
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<ChaipayNotifyTask> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return ApiResult.ok(com.chaipay.common.base.PageResult.of(tasks.page(parsed, page)));
    }

    /** 人工重发：状态归 PENDING、尝试次数归零，交给 2 秒轮询的投递线程 */
    @PostMapping("/tasks/{id}/retry")
    @PreAuthorize("hasAuthority('notify:retry')")
    public ApiResult<ChaipayNotifyTask> retryTask(@PathVariable Long id) {
        ChaipayNotifyTask task = tasks.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "通知任务不存在：" + id));
        task.setState(Enums.ChaipayNotifyStatus.PENDING);
        task.setAttempt(0);
        task.setLastResponse("人工重发");
        task.setNextRetryAt(LocalDateTime.now());
        return ApiResult.ok(tasks.save(task));
    }

    /**
     * 外盒事件列表，用于确认事件是否已成功投递。
     *
     * @param status 事件状态，可空
     * @param limit  返回条数
     * @return 事件列表
     */
    @GetMapping("/outbox")
    @PreAuthorize("hasAuthority('notify:view')")
    public ApiResult<List<OutboxEvent>> outbox(@RequestParam(required = false) String status,
                                               @RequestParam(defaultValue = "100") int limit) {
        List<OutboxEvent> source = outbox.findTop50ByOrderByIdDesc();
        return ApiResult.ok(source.stream()
                .filter(e -> status == null || status.isBlank() || e.getStatus().name().equalsIgnoreCase(status))
                .limit(Math.max(1, Math.min(500, limit)))
                .toList());
    }

    /**
     * 外盒事件分页：事件表随交易持续增长，不能固定只取最近 50 条。
     *
     * @param status   事件状态，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/outbox/page")
    @PreAuthorize("hasAuthority('notify:view')")
    public ApiResult<com.chaipay.common.base.PageResult<OutboxEvent>> outboxPage(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        Enums.OutboxStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = Enums.OutboxStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ApiResult.ok(new com.chaipay.common.base.PageResult<>(List.of(), 0, pageNum, pageSize, 0));
            }
        }
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<OutboxEvent> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return ApiResult.ok(com.chaipay.common.base.PageResult.of(outbox.page(parsed, page)));
    }

    /** 重发 outbox 事件：清空发送时间、状态回 PENDING，轮询器下一轮会重新投递 */
    @PostMapping("/outbox/{eventId}/retry")
    @PreAuthorize("hasAuthority('notify:retry')")
    public ApiResult<OutboxEvent> retryOutbox(@PathVariable String eventId) {
        OutboxEvent event = outbox.findByEventId(eventId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "事件不存在：" + eventId));
        event.setStatus(Enums.OutboxStatus.PENDING);
        event.setSentAt(null);
        return ApiResult.ok(outbox.save(event));
    }
}