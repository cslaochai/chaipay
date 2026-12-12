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

    /** 待报送队列。 */
    @GetMapping("/pending")
    @PreAuthorize("hasAuthority('declaration:view')")
    public ApiResult<List<Declaration>> pending(@RequestParam(defaultValue = "50") int limit) {
        return ApiResult.ok(declarations.pending(limit));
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