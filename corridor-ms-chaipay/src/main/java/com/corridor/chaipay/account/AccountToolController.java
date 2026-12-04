package com.corridor.chaipay.account;

import com.corridor.common.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 对账与场景剧本。放在独立前缀，避免和 /accounts/{accountNo} 抢路由。
 */
@RestController
@RequestMapping("/api/chaipay/account-tools")
public class AccountToolController {

    private final AccountReconService reconService;
    private final AccountSimulationService simulationService;

    public AccountToolController(AccountReconService reconService,
                                 AccountSimulationService simulationService) {
        this.reconService = reconService;
        this.simulationService = simulationService;
    }

    @GetMapping("/recon")
    public ApiResult<AccountReconService.ReconResult> recon() {
        return ApiResult.ok(reconService.recon());
    }

    /**
     * 场景剧本。scene 取值：seed / race / replay / withdraw-fail / withdraw-ok。
     * amountMinor 只在 race、replay、withdraw-* 里生效，默认 100 分（1 元），跑完看返回的对照数字。
     */
    @PostMapping("/sim")
    public ApiResult<Map<String, Object>> sim(@RequestParam String scene,
                                              @RequestParam(defaultValue = "5") int count,
                                              @RequestParam(defaultValue = "100") long amountMinor) {
        return switch (scene) {
            case "seed" -> ApiResult.ok(simulationService.seed(count, amountMinor));
            case "race" -> ApiResult.ok(simulationService.race(amountMinor));
            case "replay" -> ApiResult.ok(simulationService.replay(amountMinor));
            case "withdraw-fail" -> ApiResult.ok(simulationService.withdrawFail(amountMinor));
            case "withdraw-ok" -> ApiResult.ok(simulationService.withdrawOk(amountMinor));
            default -> ApiResult.fail(400, "未知场景：" + scene);
        };
    }
}

