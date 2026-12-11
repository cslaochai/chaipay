package com.chaipay.open.wallet.account.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.open.wallet.account.entity.PayAccount;
import com.chaipay.open.wallet.account.entity.PayRechargeOrder;
import com.chaipay.open.wallet.account.entity.PayWithdrawOrder;
import com.chaipay.open.wallet.account.repository.PayAccountRepository;
import com.chaipay.open.wallet.account.repository.PayAccountTxnRepository;
import com.chaipay.open.wallet.account.repository.PayRechargeOrderRepository;
import com.chaipay.open.wallet.account.repository.PayWithdrawOrderRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 账户对账。四面对账在真实系统里是四个不同来源，这里能拉到的都拉：
 *
 * <ol>
 *   <li>账户余额 = 账户流水净额（自己跟自己）</li>
 *   <li>账本负债科目余额 = 账户余额（业务账 vs 会计账）</li>
 *   <li>充值成功单合计 = 入金流水合计（单据 vs 流水）</li>
 *   <li>提现成功单合计 = 出款流水合计，且每笔成功单都有渠道流水号（单据 vs 渠道回执）</li>
 * </ol>
 *
 * <p>第 1、2 项永远应该平，不平就是代码 bug 或人工改过库；
 * 第 3、4 项在跨日、在途场景下允许短暂差异，但差异必须有单据解释，不能凭空出现。
 */
@Service
public class AccountReconService {

    private final PayAccountRepository accounts;
    private final PayAccountTxnRepository txns;
    private final PayRechargeOrderRepository recharges;
    private final PayWithdrawOrderRepository withdraws;
    private final AccountLedger ledger;

    public AccountReconService(PayAccountRepository accounts, PayAccountTxnRepository txns,
                               PayRechargeOrderRepository recharges, PayWithdrawOrderRepository withdraws,
                               AccountLedger ledger) {
        this.accounts = accounts;
        this.txns = txns;
        this.recharges = recharges;
        this.withdraws = withdraws;
        this.ledger = ledger;
    }

    /**
     * 账户对账：逐账户核对期初 + 流水 = 期末。
     */
    public ReconResult recon() {
        List<PayAccount> all = accounts.findAllByOrderByIdDesc();
        List<ReconItem> items = new ArrayList<>();
        long totalBalance = 0;
        long totalLedger = 0;

        for (PayAccount account : all) {
            long txnNet = txns.netAmountOf(account.getAccountNo());
            long liability = ledger.liabilityBalance(account.getAccountNo());
            totalBalance += account.totalMinor();
            totalLedger += liability;

            boolean cashMatched = txnNet == account.totalMinor();
            boolean ledgerMatched = liability == account.totalMinor();
            if (!cashMatched || !ledgerMatched) {
                items.add(new ReconItem(account.getAccountNo(), account.getOwnerName(), account.getOwnerType(),
                        account.getAvailableMinor(), account.getFrozenMinor(), account.totalMinor(), txnNet,
                        liability, !cashMatched ? "余额与流水不符" : "余额与账本不符"));
            }
        }

        long rechargeSuccess = recharges.findAll().stream()
                .filter(o -> o.getStatus() == Enums.RechargeStatus.SUCCESS)
                .mapToLong(PayRechargeOrder::getAmountMinor).sum();
        long rechargeTxn = txns.sumByBizType("RECHARGE");
        long withdrawSuccess = withdraws.findAll().stream()
                .filter(o -> o.getStatus() == Enums.WithdrawStatus.SUCCESS)
                .mapToLong(PayWithdrawOrder::getAmountMinor).sum();
        long withdrawTxn = txns.sumByBizType("WITHDRAW");

        long successWithoutChannelNo = recharges.findAll().stream()
                .filter(o -> o.getStatus() == Enums.RechargeStatus.SUCCESS)
                .filter(o -> o.getChannelTxnNo() == null || o.getChannelTxnNo().isBlank())
                .count();

        boolean balanced = items.isEmpty()
                && totalBalance == totalLedger
                && rechargeSuccess == rechargeTxn
                && withdrawSuccess == withdrawTxn
                && successWithoutChannelNo == 0;

        return new ReconResult(LocalDateTime.now(), balanced, all.size(), items,
                new Summary(totalBalance, totalLedger, ledger.bankBalance(), ledger.feeRevenueBalance(),
                        ledger.merchantPendingBalance(), rechargeSuccess, rechargeTxn,
                        withdrawSuccess, withdrawTxn, successWithoutChannelNo));
    }

    public record ReconResult(LocalDateTime checkedAt, boolean balanced, int accountCount,
                              List<ReconItem> mismatches, Summary summary) {
    }

    public record ReconItem(String accountNo, String ownerName, String ownerType, long availableMinor,
                            long frozenMinor, long accountTotalMinor, long txnNetMinor, long ledgerMinor,
                            String note) {
    }

    public record Summary(long accountTotalMinor, long ledgerLiabilityMinor, long bankAssetMinor,
                          long feeRevenueMinor, long merchantPendingMinor, long rechargeSuccessMinor,
                          long rechargeTxnMinor, long withdrawSuccessMinor, long withdrawTxnMinor,
                          long successOrdersWithoutChannelNo) {
    }
}
