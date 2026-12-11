package com.chaipay.portal;

import com.chaipay.auth.security.LoginUser;
import com.chaipay.common.base.ApiResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 运营台「商户账户」接口。
 *
 * <p>只做平台侧的两件事：看某个商户的资金与结算卡全貌、审核商户提交的结算卡变更。
 * 路径走 /api/platform，不进商户的 /api/mch，鉴权仍由 SecurityConfig 限定平台主体。
 */
@RestController
@RequestMapping("/api/platform/merchant-accounts")
public class MchAdminController {

    private final MchPortalService portal;

    public MchAdminController(MchPortalService portal) {
        this.portal = portal;
    }

    /**
     * 商户账户汇总。
     *
     * @param merchantNo 商户号
     */
    @GetMapping("/{merchantNo}")
    @PreAuthorize("hasAuthority('merchant:view')")
    public ApiResult<MchPortalService.PlatformAccountView> summary(@PathVariable String merchantNo) {
        return ApiResult.ok(portal.platformAccount(merchantNo));
    }

    /**
     * 审核结算卡。
     *
     * @param merchantNo 商户号
     * @param cardId     结算卡主键
     * @param approve    true 通过，false 驳回
     * @param note       审核备注
     */
    @PostMapping("/{merchantNo}/settle-cards/{cardId}/review")
    @PreAuthorize("hasAuthority('merchant:edit')")
    public ApiResult<MchPortalService.SettleCardView> review(@PathVariable String merchantNo,
                                                             @PathVariable Long cardId,
                                                             @RequestParam boolean approve,
                                                             @RequestParam(required = false) String note) {
        String reviewer = "platform";
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser user) {
            reviewer = user.getUsername();
        }
        return ApiResult.ok(portal.reviewSettleCard(merchantNo, cardId, approve, note, reviewer));
    }
}