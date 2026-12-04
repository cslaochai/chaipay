package com.corridor.chaipay.account;

import com.corridor.chaipay.entity.PayAccount;
import com.corridor.chaipay.entity.PayAccountTxn;
import com.corridor.common.ApiResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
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

    @PostMapping
    public ApiResult<PayAccount> open(@Valid @RequestBody AccountDtos.Open request) {
        return ApiResult.ok(accountService.open(request));
    }

    @GetMapping
    public ApiResult<List<PayAccount>> list(@RequestParam(required = false) String ownerType) {
        return ApiResult.ok(accountService.list(ownerType));
    }

    @GetMapping("/{accountNo}")
    public ApiResult<PayAccount> detail(@PathVariable String accountNo) {
        return ApiResult.ok(accountService.require(accountNo));
    }

    @GetMapping("/{accountNo}/txns")
    public ApiResult<List<PayAccountTxn>> txns(@PathVariable String accountNo,
                                               @RequestParam(defaultValue = "30") int limit) {
        return ApiResult.ok(accountService.txnsOf(accountNo, limit));
    }

    @PostMapping("/{accountNo}/freeze")
    public ApiResult<PayAccountTxn> freeze(@PathVariable String accountNo,
                                           @Valid @RequestBody AmountBody body) {
        return ApiResult.ok(accountService.freeze(accountNo, body.amountMinor(), body.bizNo(), body.remark()));
    }

    @PostMapping("/{accountNo}/unfreeze")
    public ApiResult<PayAccountTxn> unfreeze(@PathVariable String accountNo,
                                             @Valid @RequestBody AmountBody body) {
        return ApiResult.ok(accountService.unfreeze(accountNo, body.amountMinor(), body.bizNo(), body.remark()));
    }

    @PostMapping("/{accountNo}/debit")
    public ApiResult<PayAccountTxn> debit(@PathVariable String accountNo,
                                          @Valid @RequestBody AmountBody body) {
        return ApiResult.ok(accountService.debit(accountNo, body.amountMinor(), body.bizNo(), body.remark()));
    }

    @PostMapping("/{accountNo}/pay")
    public ApiResult<AccountService.WalletPayResult> pay(@PathVariable String accountNo,
                                                         @Valid @RequestBody PayBody body) {
        return ApiResult.ok(accountService.pay(new AccountDtos.WalletPay(accountNo, body.outTradeNo(),
                body.amountMinor(), body.subject())));
    }

    public record AmountBody(@Min(1) long amountMinor, @NotBlank String bizNo, String remark) {
    }

    public record PayBody(@NotBlank String outTradeNo, @Min(1) long amountMinor, String subject) {
    }
}
