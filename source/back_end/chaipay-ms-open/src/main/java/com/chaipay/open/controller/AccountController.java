package com.chaipay.open.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.common.base.PageResult;
import com.chaipay.open.dto.AccountAmountDTO;
import com.chaipay.open.dto.AccountOpenDTO;
import com.chaipay.open.dto.AccountPayDTO;
import com.chaipay.open.dto.AccountTxnPageQueryDTO;
import com.chaipay.open.dto.AccountWalletPayDTO;
import com.chaipay.open.entity.PayAccount;
import com.chaipay.open.entity.PayAccountTxn;
import com.chaipay.open.service.AccountService;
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

/**
 * 账户接口。演示环境不做登录鉴权，但真实系统里这一组接口必须挂在运营后台的权限后，
 * 尤其冻结/解冻/扣款，属于能直接动人钱袋子的操作，至少要二次确认加审计日志。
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
    public ApiResult<PayAccount> open(@Valid @RequestBody AccountOpenDTO request) {
        return ApiResult.ok(accountService.open(request));
    }

    /**
     * 账户列表，可按主体类型过滤。
     *
     * @param ownerType 主体类型：BUYER / MERCHANT / PLATFORM，可空
     * @return 账户列表
     */
    @GetMapping
    public ApiResult<List<PayAccount>> list(@RequestParam(required = false) String ownerType) {
        return ApiResult.ok(accountService.list(ownerType));
    }

    /**
     * 账户详情，含可用余额与冻结余额。
     *
     * @param accountNo 账户号
     * @return 账户信息
     */
    @GetMapping("/{accountNo}")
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
    public ApiResult<AccountService.WalletPayResult> pay(@PathVariable String accountNo,
                                                         @Valid @RequestBody AccountPayDTO body) {
                                                         return ApiResult.ok(accountService.pay(new AccountWalletPayDTO(accountNo, body.outTradeNo(),
                body.amountMinor(), body.subject())));
    }
}
