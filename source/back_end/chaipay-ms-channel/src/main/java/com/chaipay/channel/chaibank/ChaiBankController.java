package com.chaipay.channel.chaibank;

import com.chaipay.channel.chaibank.ChaiBankDtos.BankAccount;
import com.chaipay.channel.chaibank.ChaiBankDtos.BankAuth;
import com.chaipay.channel.chaibank.ChaiBankDtos.BankPayout;
import com.chaipay.channel.chaibank.ChaiBankDtos.CardAuthCommand;
import com.chaipay.channel.chaibank.ChaiBankDtos.ThreeDsSession;
import com.chaipay.common.base.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 银行直连联调口：IDE 里点一下就能验证"银行那边到底扣没扣"。
 *
 * <p>清算入账与出款由结算流程自动触发，这里是手工补单和排障用的入口。
 */
@RestController
@RequestMapping("/channel/chaibank")
public class ChaiBankController {

    private final ChaiBankService chaiBank;

    public ChaiBankController(ChaiBankService chaiBank) {
        this.chaiBank = chaiBank;
    }

    /** 银行账户余额。 */
    @GetMapping("/accounts")
    public ApiResult<List<BankAccount>> accounts() {
        return ApiResult.ok(chaiBank.accounts());
    }

    /** 出款在银行侧的状态。 */
    @GetMapping("/payouts/{payoutNo}")
    public ApiResult<BankPayout> payout(@PathVariable String payoutNo) {
        return ApiResult.ok(chaiBank.payoutStatus(payoutNo));
    }

    /** 手工清算入账（补单/联调用）。 */
    @PostMapping("/credit")
    public ApiResult<Boolean> credit(@RequestParam String batchNo, @RequestParam long netMinor,
                                     @RequestParam(defaultValue = "CNY") String currency) {
        return ApiResult.ok(chaiBank.creditSettlement(batchNo, currency, netMinor));
    }

    /** 直连发卡行授权，验证 51/14/61/3DS 这些码。 */
    @PostMapping("/authorize")
    public ApiResult<BankAuth> authorize(@RequestBody CardAuthCommand command) {
        return ApiResult.ok(chaiBank.authorize(command));
    }

    /** 3DS 挑战结果回填。 */
    @PostMapping("/challenge")
    public ApiResult<BankAuth> challenge(@RequestParam String authNo, @RequestParam boolean approve) {
        return ApiResult.ok(chaiBank.challenge(authNo, approve));
    }

    /** 3DS2 发起认证：frictionless 直接回 ECI/CAVV，大额转挑战。 */
    @PostMapping("/3ds/authenticate")
    public ApiResult<ThreeDsSession> threeDsStart(@RequestParam String authNo,
                                                             @RequestParam(required = false) String deviceChannel) {
        return ApiResult.ok(chaiBank.threeDsStart(authNo, deviceChannel));
    }

    /** 3DS2 提交挑战码。 */
    @PostMapping("/3ds/challenge")
    public ApiResult<ThreeDsSession> threeDsChallenge(@RequestParam String transId,
                                                                 @RequestParam String otp) {
        return ApiResult.ok(chaiBank.threeDsChallenge(transId, otp));
    }
}