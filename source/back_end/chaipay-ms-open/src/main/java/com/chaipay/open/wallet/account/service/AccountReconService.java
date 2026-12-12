package com.chaipay.open.wallet.account.service;

import com.chaipay.open.wallet.account.mapper.AccountReconMapper;
import com.chaipay.open.wallet.account.repository.PayAccountTxnRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    private final PayAccountTxnRepository txns;
    private final AccountReconMapper reconMapper;
    private final AccountLedger ledger;

    public AccountReconService(PayAccountTxnRepository txns, AccountReconMapper reconMapper,
                               AccountLedger ledger) {
        this.txns = txns;
        this.reconMapper = reconMapper;
        this.ledger = ledger;
    }

    /**
     * 账户对账：账户余额、流水净额、账本负债三方在库里聚合，只把不平的行捞回来。
     *
     * <p>以前是逐账户各查两次，一万七千个账户就是三万多次往返、二十秒；
     * 账不平的账户本来就是极少数，让数据库筛完再返回才划算。
     */
    public ReconResult recon() {
        List<ReconItem> items = new ArrayList<>();
        List<Map<String, Object>> rows = reconMapper.mismatchAccounts();
        for (Map<String, Object> row : rows) {
            long accountTotal = asLong(row.get("account_total"));
            long txnNet = asLong(row.get("txn_net"));
            long liability = asLong(row.get("ledger_minor"));
            boolean cashMatched = txnNet == accountTotal;
            boolean ledgerMatched = liability == accountTotal;
            items.add(new ReconItem(str(row.get("account_no")), str(row.get("owner_name")),
                    str(row.get("owner_type")), asLong(row.get("available_minor")),
                    asLong(row.get("frozen_minor")), accountTotal, txnNet, liability,
                    !cashMatched ? "余额与流水不符" : "余额与账本不符"));
        }

        Map<String, Object> totals = reconMapper.accountTotals();
        int accountCount = (int) asLong(totals.get("cnt"));
        long totalBalance = asLong(totals.get("total_minor"));
        long totalLedger = reconMapper.ledgerLiabilityTotal();

        long rechargeSuccess = reconMapper.rechargeSuccessTotal();
        long rechargeTxn = txns.sumByBizType("RECHARGE");
        long withdrawSuccess = reconMapper.withdrawSuccessTotal();
        long withdrawTxn = txns.sumByBizType("WITHDRAW");

        long successWithoutChannelNo = reconMapper.rechargeSuccessWithoutChannelNo();

        boolean balanced = items.isEmpty()
                && totalBalance == totalLedger
                && rechargeSuccess == rechargeTxn
                && withdrawSuccess == withdrawTxn
                && successWithoutChannelNo == 0;

        return new ReconResult(LocalDateTime.now(), balanced, accountCount, items,
                new Summary(totalBalance, totalLedger, ledger.bankBalance(), ledger.feeRevenueBalance(),
                        ledger.merchantPendingBalance(), rechargeSuccess, rechargeTxn,
                        withdrawSuccess, withdrawTxn, successWithoutChannelNo));
    }

    /** SUM 在驱动里可能是 BigDecimal，统一按 Number 取长整型 */
    private static long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static String str(Object value) {
        return value == null ? "" : value.toString();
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
