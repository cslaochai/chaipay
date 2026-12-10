package com.chaipay.open.service;

import com.chaipay.open.dto.AccountOpenDTO;
import com.chaipay.open.dto.AccountWalletPayDTO;
import com.chaipay.open.entity.PayAccount;
import com.chaipay.open.entity.PayAccountTxn;
import com.chaipay.open.entity.PayRechargeOrder;
import com.chaipay.open.entity.PayWithdrawOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 账户场景剧本。面试现场没法靠手点造出「并发扣款」「回调重放」这类场景，
 * 所以把它们做成一次性可复现的剧本：跑一遍，结果直接摆在页面上。
 */
@Service
public class AccountSimulationService {

    private static final Logger log = LoggerFactory.getLogger(AccountSimulationService.class);

    private static final String[][] PATIENTS = {
            {"P20261203001", "王苗苗"}, {"P20261203002", "郁莲芬"}, {"P20261203003", "周立群"},
            {"P20261203004", "郭庆丰"}, {"P20261203005", "谭雪梅"}, {"P20261203006", "刘家成"},
            {"P20261203007", "陈慧兰"}, {"P20261203008", "赵启明"}
    };

    private final AccountService accountService;
    private final RechargeService rechargeService;
    private final WithdrawService withdrawService;

    public AccountSimulationService(AccountService accountService, RechargeService rechargeService,
                                    WithdrawService withdrawService) {
        this.accountService = accountService;
        this.rechargeService = rechargeService;
        this.withdrawService = withdrawService;
    }

    /** 开户 + 入金：造一批买家钱包，余额从几十到几百不等，和真实门诊预存差不多量级 */
    public Map<String, Object> seed(int count, long amountMinor) {
        int n = Math.min(Math.max(count, 1), PATIENTS.length);
        List<String> created = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            PayAccount account = accountService.open(new AccountOpenDTO("BUYER", PATIENTS[i][0],
                    PATIENTS[i][1], "CNY", null, null));
            PayRechargeOrder order = rechargeService.create(account.getAccountNo(),
                    amountMinor + i * 100L, "BANK_SIM");
            rechargeService.confirm(order.getRechargeNo(), "SIM-" + order.getRechargeNo());
            created.add(account.getAccountNo() + "/" + account.getOwnerName());
        }
        return Map.of("scene", "seed", "accounts", created, "count", created.size());
    }

    /**
     * 并发扣款：同一个账户，余额只够 10 笔，同时发 12 笔。
     * 期望结果：成功笔数 = 余额能覆盖的笔数，绝不多扣一分。
     */
    public Map<String, Object> race(long amountMinor) {
        PayAccount account = accountService.open(new AccountOpenDTO("BUYER", "P-SIM-RACE", "并发测试账户",
                "CNY", 1_000_000L, 1_000_000L));
        // 故意只准备 10 笔的钱，让 12 个并发请求去抢
        PayRechargeOrder recharge = rechargeService.create(account.getAccountNo(), amountMinor * 10, "ADMIN");
        rechargeService.confirm(recharge.getRechargeNo(), "SIM-RACE-" + recharge.getRechargeNo());

        long balance = accountService.require(account.getAccountNo()).getAvailableMinor();
        int attempts = 12;
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(attempts);
        for (int i = 0; i < attempts; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    accountService.debit(account.getAccountNo(), amountMinor, "RACE-" + System.nanoTime(), "并发扣款");
                    ok.incrementAndGet();
                } catch (Exception e) {
                    rejected.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        try {
            done.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();

        PayAccount after = accountService.require(account.getAccountNo());
        log.info("并发扣款 scene race amount={} balanceBefore={} ok={} rejected={} balanceAfter={}",
                 amountMinor, balance, ok.get(), rejected.get(), after.getAvailableMinor());

        return Map.of("scene", "race",
                "accountNo", account.getAccountNo(),
                "amountMinor", amountMinor,
                "balanceBeforeMinor", balance,
                "attempts", attempts,
                "success", ok.get(),
                "rejected", rejected.get(),
                "balanceAfterMinor", after.getAvailableMinor(),
                "frozenAfterMinor", after.getFrozenMinor(),
                "expectedDeductMinor", (long) ok.get() * amountMinor);
    }

    /**
     * 回调重放：同一张充值单连打 5 次确认，再拿同一个 outTradeNo 连付 3 次。
     * 期望：只入账一次、只扣款一次。
     */
    public Map<String, Object> replay(long amountMinor) {
        PayAccount account = accountService.open(new AccountOpenDTO("BUYER", "P-SIM-REPLAY", "回调重放账户",
                "CNY", null, null));
        PayRechargeOrder order = rechargeService.create(account.getAccountNo(), amountMinor, "BANK_SIM");
        int confirmCalls = 5;
        PayRechargeOrder last = null;
        for (int i = 0; i < confirmCalls; i++) {
            last = rechargeService.confirm(order.getRechargeNo(), "SIM-REPLAY-" + order.getRechargeNo());
        }

        int payCalls = 3;
        AccountService.WalletPayResult payResult = null;
        for (int i = 0; i < payCalls; i++) {
            payResult = accountService.pay(new AccountWalletPayDTO(account.getAccountNo(), "OT-REPLAY-001",
                    amountMinor, "重放测试支付"));
        }

        List<PayAccountTxn> txns = accountService.txnsOf(account.getAccountNo(), 50);
        long rechargeTxnCount = txns.stream().filter(t -> "RECHARGE".equals(t.getBizType())).count();
        long payTxnCount = txns.stream().filter(t -> "PAY".equals(t.getBizType())).count();
        PayAccount after = accountService.require(account.getAccountNo());

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("scene", "replay");
        result.put("rechargeNo", order.getRechargeNo());
        result.put("confirmCalls", confirmCalls);
        result.put("rechargeStatus", last == null ? "UNKNOWN" : last.getStatus());
        result.put("rechargeTxnCount", rechargeTxnCount);
        result.put("payCalls", payCalls);
        result.put("payStatus", payResult == null ? "UNKNOWN" : payResult.status());
        result.put("payTxnCount", payTxnCount);
        result.put("balanceAfterMinor", after.getAvailableMinor());
        result.put("expectedDeductCount", 1);
        return result;
    }

    /**
     * 提现失败退回：受理 → 银行退票 → 本金和手续费都要回来。
     * 期望：余额回到受理前，手续费收入也被冲掉。
     */
    public Map<String, Object> withdrawFail(long amountMinor) {
        PayAccount account = accountService.open(new AccountOpenDTO("BUYER", "P-SIM-WDR", "提现测试账户",
                "CNY", null, null));
        PayRechargeOrder recharge = rechargeService.create(account.getAccountNo(), amountMinor * 2, "BANK_SIM");
        rechargeService.confirm(recharge.getRechargeNo(), "SIM-WDR-" + recharge.getRechargeNo());

        long before = accountService.require(account.getAccountNo()).totalMinor();
        PayWithdrawOrder order = withdrawService.apply(account.getAccountNo(), amountMinor, "6222020200123456");
        PayWithdrawOrder failed = withdrawService.fail(order.getWithdrawNo(), "银行退票：户名不符");

        PayAccount after = accountService.require(account.getAccountNo());
        long fee = order.getFeeMinor();
        return Map.of("scene", "withdraw-fail",
                "withdrawNo", order.getWithdrawNo(),
                "status", failed.getStatus(),
                "amountMinor", amountMinor,
                "feeMinor", fee,
                "balanceBeforeMinor", before,
                "availableAfterMinor", after.getAvailableMinor(),
                "frozenAfterMinor", after.getFrozenMinor(),
                "refunded", after.totalMinor() == before);
    }

    /** 提现成功：受理 → 出款，验证冻结销账与账本出款分录 */
    public Map<String, Object> withdrawOk(long amountMinor) {
        PayAccount account = accountService.open(new AccountOpenDTO("BUYER", "P-SIM-WDROK", "提现成功账户",
                "CNY", null, null));
        PayRechargeOrder recharge = rechargeService.create(account.getAccountNo(), amountMinor * 2, "BANK_SIM");
        rechargeService.confirm(recharge.getRechargeNo(), "SIM-WDROK-" + recharge.getRechargeNo());

        long before = accountService.require(account.getAccountNo()).totalMinor();
        PayWithdrawOrder order = withdrawService.apply(account.getAccountNo(), amountMinor, "6222020200123456");
        PayWithdrawOrder settled = withdrawService.settle(order.getWithdrawNo());

        PayAccount after = accountService.require(account.getAccountNo());
        return Map.of("scene", "withdraw-ok",
                "withdrawNo", order.getWithdrawNo(),
                "status", settled.getStatus(),
                "amountMinor", amountMinor,
                "feeMinor", order.getFeeMinor(),
                "balanceBeforeMinor", before,
                "availableAfterMinor", after.getAvailableMinor(),
                "frozenAfterMinor", after.getFrozenMinor(),
                "arriveDate", order.getArriveDate().toString());
    }
}
