package com.chaipay.open.wallet.account.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.open.wallet.account.service.AccountReconService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 账户对账查询。放在独立前缀，避免和 /accounts/{accountNo} 抢路由。
 */
@Validated
@RestController
@RequestMapping("/api/chaipay/account-tools")
public class AccountToolController {

    private final AccountReconService reconService;

    public AccountToolController(AccountReconService reconService) {
        this.reconService = reconService;
    }

    /**
     * 账户对账：核对上期余额 + 当期流水 = 期末余额，差异必须为 0。
     *
     * @return 对账结果
     */
    @GetMapping("/recon")
    @PreAuthorize("hasAuthority('recon:view')")
    public ApiResult<AccountReconService.ReconResult> recon() {
        return ApiResult.ok(reconService.recon());
    }
}