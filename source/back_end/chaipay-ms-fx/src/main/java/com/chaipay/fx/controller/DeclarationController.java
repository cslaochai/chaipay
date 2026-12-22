package com.chaipay.fx.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.fx.entity.Declaration;
import com.chaipay.fx.service.DeclarationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 涉外收付申报：跨境收款逐笔生成、按批次报送、拿回执闭环。
 */
@RestController
@RequestMapping("/api/declarations")
public class DeclarationController {

    private final DeclarationService declarations;

    public DeclarationController(DeclarationService declarations) {
        this.declarations = declarations;
    }

    /** 最近申报，倒序。 */
    @GetMapping
    @PreAuthorize("hasAuthority('declaration:view')")
    public ApiResult<List<Declaration>> list(@RequestParam(defaultValue = "50") int limit) {
        return ApiResult.ok(declarations.recent(limit));
    }

    /**
     * 申报列表分页：服务端切页，total 是库里符合条件的总条数。
     *
     * @param status   状态，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('declaration:view')")
    public ApiResult<com.chaipay.common.base.PageResult<Declaration>> page(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(declarations.page(status, pageNum, pageSize));
    }

    /** 待报送队列。 */
    @GetMapping("/pending")
    @PreAuthorize("hasAuthority('declaration:view')")
    public ApiResult<List<Declaration>> pending(@RequestParam(defaultValue = "50") int limit) {
        return ApiResult.ok(declarations.pending(limit));
    }

    /**
     * 头部指标：各状态全量条数。
     *
     * @return 状态 -> 条数
     */
    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('declaration:view')")
    public ApiResult<java.util.Map<String, Long>> stats() {
        return ApiResult.ok(declarations.counts());
    }

    /** 报送一张申报单，拿回执号。 */
    @PostMapping("/{declarationNo}/submit")
    @PreAuthorize("hasAuthority('declaration:submit')")
    public ApiResult<Declaration> submit(@PathVariable String declarationNo) {
        return ApiResult.ok(declarations.submit(declarationNo));
    }

    /** 银行受理，申报闭环。 */
    @PostMapping("/{declarationNo}/accept")
    @PreAuthorize("hasAuthority('declaration:submit')")
    public ApiResult<Declaration> accept(@PathVariable String declarationNo) {
        return ApiResult.ok(declarations.accept(declarationNo));
    }
}