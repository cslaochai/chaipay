package com.chaipay.open.wallet.account.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageResult;
import com.chaipay.open.wallet.account.dto.AccountAmountDTO;
import com.chaipay.open.wallet.account.dto.AccountOpenDTO;
import com.chaipay.open.wallet.account.dto.AccountPayDTO;
import com.chaipay.open.wallet.account.dto.AccountTxnPageQueryDTO;
import com.chaipay.open.wallet.account.dto.AccountWalletPayDTO;
import com.chaipay.open.wallet.account.entity.PayAccount;
import com.chaipay.open.wallet.account.entity.PayAccountTxn;
import com.chaipay.open.wallet.account.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 财付宝钱包账户：运营台侧的开户、冻结解冻、扣款、余额支付与流水分页。
 *
 * <p>冻结/解冻/扣款能直接动人钱袋子，权限点单独拆成 account:freeze，
 * 不和普通账户操作共用 account:operate，避免一个运营岗顺手就把钱冻了。
 */
@RestController
@RequestMapping("/api/chaipay/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    /**
     * 开立支付账户（买家钱包 / 商户结算 / 平台待清算）。
     *
     * @param request 开户参数
     * @return 新建账户
     */
    @PostMapping
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayAccount> open(@Valid @RequestBody AccountOpenDTO request) {
        return ApiResult.ok(accountService.open(request));
    }

    /**
     * 账户列表，可按主体类型与关键字检索，条数下推到数据库。
     *
     * @param ownerType 主体类型：BUYER / MERCHANT / PLATFORM，可空
     * @param keyword   账户号或主体名，可空
     * @param limit     返回条数，默认 100，最大 500
     * @return 账户列表
     */
    @GetMapping
    @PreAuthorize("hasAuthority('account:view')")
    public ApiResult<List<PayAccount>> list(@RequestParam(required = false) String ownerType,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(defaultValue = "100") int limit) {
        return ApiResult.ok(accountService.search(ownerType, keyword, limit));
    }

    /**
     * 账户列表分页：运营台列表走这里，total 是库里真实户数。
     *
     * @param ownerType 主体类型：BUYER / MERCHANT / PLATFORM，可空
     * @param keyword   账户号或主体名，可空
     * @param pageNum   页码
     * @param pageSize  每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('account:view')")
    public ApiResult<com.chaipay.common.base.PageResult<PayAccount>> page(
            @RequestParam(required = false) String ownerType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(accountService.page(ownerType, keyword, pageNum, pageSize));
    }

    /**
     * 账户详情，含可用余额与冻结余额。
     *
     * @param accountNo 账户号
     * @return 账户信息
     */
    @GetMapping("/{accountNo}")
    @PreAuthorize("hasAuthority('account:view')")
    public ApiResult<PayAccount> detail(@PathVariable String accountNo) {
        return ApiResult.ok(accountService.require(accountNo));
    }

    /**
     * 账户流水分页查询，按时间倒序。
     *
     * @param accountNo 账户号
     * @param query     分页与筛选条件
     * @return 流水分页结果
     */
    @GetMapping("/{accountNo}/txns")
    @PreAuthorize("hasAuthority('account:view')")
    public ApiResult<PageResult<PayAccountTxn>> txns(@PathVariable String accountNo,
                                                     @ModelAttribute AccountTxnPageQueryDTO query) {
        return ApiResult.ok(accountService.txnsPage(accountNo, query));
    }

    /**
     * 冻结金额：可用余额转冻结，常用于下单占款或风控拦截。
     *
     * @param accountNo 账户号
     * @param body      冻结金额与业务单号
     * @return 本次冻结流水
     */
    @PostMapping("/{accountNo}/freeze")
    @PreAuthorize("hasAuthority('account:freeze')")
    public ApiResult<PayAccountTxn> freeze(@PathVariable String accountNo,
                                           @Valid @RequestBody AccountAmountDTO body) {
        return ApiResult.ok(accountService.freeze(accountNo, body.amountMinor(), body.bizNo(), body.remark()));
    }

    /**
     * 解冻金额：冻结余额转回可用。
     *
     * @param accountNo 账户号
     * @param body      解冻金额与业务单号
     * @return 本次解冻流水
     */
    @PostMapping("/{accountNo}/unfreeze")
    @PreAuthorize("hasAuthority('account:freeze')")
    public ApiResult<PayAccountTxn> unfreeze(@PathVariable String accountNo,
                                             @Valid @RequestBody AccountAmountDTO body) {
        return ApiResult.ok(accountService.unfreeze(accountNo, body.amountMinor(), body.bizNo(), body.remark()));
    }

    /**
     * 直接扣款：从可用余额扣减，仅用于运营调账，正常消费走 pay。
     *
     * @param accountNo 账户号
     * @param body      扣款金额与业务单号
     * @return 本次扣款流水
     */
    @PostMapping("/{accountNo}/debit")
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<PayAccountTxn> debit(@PathVariable String accountNo,
                                          @Valid @RequestBody AccountAmountDTO body) {
        return ApiResult.ok(accountService.debit(accountNo, body.amountMinor(), body.bizNo(), body.remark()));
    }

    /**
     * 余额支付：扣买家余额、加商户待结算，并在账本上记一对分录。
     *
     * @param accountNo 买家账户号
     * @param body      收款商户与金额
     * @return 支付结果，含流水与账务批次号
     */
    @PostMapping("/{accountNo}/pay")
    @PreAuthorize("hasAuthority('account:operate')")
    public ApiResult<AccountService.WalletPayResult> pay(@PathVariable String accountNo,
                                                         @Valid @RequestBody AccountPayDTO body) {
                                                         return ApiResult.ok(accountService.pay(new AccountWalletPayDTO(accountNo, body.outTradeNo(),
                body.amountMinor(), body.subject())));
    }
}