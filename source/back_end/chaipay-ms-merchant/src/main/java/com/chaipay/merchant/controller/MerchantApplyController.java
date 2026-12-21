package com.chaipay.merchant.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageParam;
import com.chaipay.common.base.PageResult;
import com.chaipay.merchant.dto.ApplyReviewDTO;
import com.chaipay.merchant.dto.MerchantApplyDTO;
import com.chaipay.merchant.entity.MerchantApply;
import com.chaipay.merchant.service.MerchantApplyService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 商户进件接口：提交、补件、审核。
 */
@RestController
@RequestMapping("/api/merchant-applies")
public class MerchantApplyController {

    private final MerchantApplyService applyService;

    public MerchantApplyController(MerchantApplyService applyService) {
        this.applyService = applyService;
    }

    /**
     * 申请单列表。
     *
     * @param status  状态，可空
     * @param keyword 关键字，可空
     * @return 申请单
     */
    @GetMapping
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<List<MerchantApply>> list(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword) {
        return ApiResult.ok(applyService.list(status, keyword));
    }

    /**
     * 申请单分页：运营台进件列表用，带真实总数。
     *
     * @param status  状态，可空
     * @param keyword 关键字，可空
     * @param param   页码与每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<PageResult<MerchantApply>> page(@RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String keyword,
                                                     @ModelAttribute PageParam param) {
        return ApiResult.ok(applyService.page(status, keyword, param));
    }

    /**
     * 申请单详情，带审核轨迹。
     *
     * @param applyNo 申请号
     * @return 详情
     */
    @GetMapping("/{applyNo}")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<MerchantApplyService.Detail> detail(@PathVariable String applyNo) {
        return ApiResult.ok(applyService.detail(applyNo));
    }

    /**
     * 提交进件。
     *
     * @param form 资料
     * @return 新建的申请单
     */
    @PostMapping
    @PreAuthorize("hasAuthority('merchant:create')")
    public ApiResult<MerchantApply> submit(@RequestBody MerchantApplyDTO form) {
        return ApiResult.ok(applyService.submit(form));
    }

    /**
     * 补件。
     *
     * @param applyNo 申请号
     * @param form    新资料
     * @return 更新后的申请单
     */
    @PutMapping("/{applyNo}")
    @PreAuthorize("hasAuthority('merchant:review')")
    public ApiResult<MerchantApply> supplement(@PathVariable String applyNo,
                                               @RequestBody MerchantApplyDTO form) {
        return ApiResult.ok(applyService.supplement(applyNo, form));
    }

    /**
     * 审核：通过即生成商户号。
     *
     * @param applyNo        申请号
     * @param form           审核表单
     * @param authentication 当前登录人
     * @return 审核后的申请单
     */
    @PostMapping("/{applyNo}/review")
    @PreAuthorize("hasAuthority('merchant:review')")
    public ApiResult<MerchantApply> review(@PathVariable String applyNo,
                                           @RequestBody ApplyReviewDTO form,
                                           Authentication authentication) {
        return ApiResult.ok(applyService.review(applyNo, form, authentication.getName()));
    }
}
