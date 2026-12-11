package com.chaipay.open.wallet.account.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.service.LedgerService;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 账户资金动作与账本的衔接点。
 *
 * <p>账户表只回答「这个人现在有多少钱」，账本回答「这些钱从哪来、对应谁的负债」。
 * 两者必须同步变动：只更新余额不记账，平台就说不清备付金池子里哪部分是用户的钱；
 * 只记账不改余额，用户看不到钱。所以每个资金方法都在同一个事务里做完两件事。
 */
@Component
public class AccountLedger {

    /** 银行备付金账户：充值进来钱记这里，提现出去从这里扣 */
    public static final String BANK_SIM = "ASSET:BANK_SIM";

    /** 商户待清算负债：余额支付先记这里，结算时再转到商户头上 */
    public static final String MERCHANT_PENDING = "LIAB:MERCHANT_PENDING";

    /** 提现手续费收入 */
    public static final String FEE_REVENUE = "REVENUE:WITHDRAW_FEE";

    private final LedgerService ledger;

    public AccountLedger(LedgerService ledger) {
        this.ledger = ledger;
    }

    /**
     * 启动时把平台自有的几个科目先建出来。
     * 不预热的话，并发首笔入金会有两个线程同时判断「科目不存在」再各自 insert，
     * 一个成功一个撞唯一键，那笔业务就白跑一次。
     */
    @PostConstruct
    public void warmUpAccounts() {
        ledger.ensureAccount(PostingDTO.debit(BANK_SIM, "备付金-银行", Enums.AccountType.ASSET, 1, "CNY"));
        ledger.ensureAccount(PostingDTO.credit(MERCHANT_PENDING, "商户待清算", Enums.AccountType.LIABILITY, 1, "CNY"));
        ledger.ensureAccount(PostingDTO.credit(FEE_REVENUE, "提现手续费收入", Enums.AccountType.REVENUE, 1, "CNY"));
    }

    /** 每个账户在账本里对应一个负债科目，账户号即科目号，对账时能一一对上 */
    public static String liabilityOf(String accountNo) {
        return "LIAB:ACCT:" + accountNo;
    }

    /**
     * 充值入账：银行备付金增加，用户钱包负债增加。
     */
    public void recharge(String accountNo, String ownerName, long amountMinor, String currency, String refNo) {
        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit(BANK_SIM, "备付金-银行", Enums.AccountType.ASSET, amountMinor, currency));
        postings.add(PostingDTO.credit(liabilityOf(accountNo), "用户余额-" + ownerName,
                Enums.AccountType.LIABILITY, amountMinor, currency));
        ledger.post(Enums.LedgerBizType.ACCOUNT_RECHARGE, refNo, postings);
    }

    /**
     * 余额支付入账：买家负债减少，商户待结算应付增加。
     */
    public void pay(String accountNo, String ownerName, long amountMinor, String currency, String refNo) {
        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit(liabilityOf(accountNo), "用户余额-" + ownerName,
                Enums.AccountType.LIABILITY, amountMinor, currency));
        postings.add(PostingDTO.credit(MERCHANT_PENDING, "商户待清算", Enums.AccountType.LIABILITY, amountMinor, currency));
        ledger.post(Enums.LedgerBizType.ACCOUNT_PAY, refNo, postings);
    }

    /** 提现出款：用户负债减少，钱回银行 */
    public void withdraw(String accountNo, String ownerName, long amountMinor, String currency, String refNo) {
        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit(liabilityOf(accountNo), "用户余额-" + ownerName,
                Enums.AccountType.LIABILITY, amountMinor, currency));
        postings.add(PostingDTO.credit(BANK_SIM, "备付金-银行", Enums.AccountType.ASSET, amountMinor, currency));
        ledger.post(Enums.LedgerBizType.ACCOUNT_WITHDRAW, refNo, postings);
    }

    /** 手续费确认收入（受理时收，失败时冲回） */
    public void withdrawFee(String accountNo, String ownerName, long feeMinor, String currency,
                            String refNo, boolean reverse) {
        if (feeMinor <= 0) {
            return;
        }
        List<PostingDTO> postings = new ArrayList<>();
        if (reverse) {
            postings.add(PostingDTO.debit(FEE_REVENUE, "提现手续费收入", Enums.AccountType.REVENUE, feeMinor, currency));
            postings.add(PostingDTO.credit(liabilityOf(accountNo), "用户余额-" + ownerName,
                    Enums.AccountType.LIABILITY, feeMinor, currency));
        } else {
            postings.add(PostingDTO.debit(liabilityOf(accountNo), "用户余额-" + ownerName,
                    Enums.AccountType.LIABILITY, feeMinor, currency));
            postings.add(PostingDTO.credit(FEE_REVENUE, "提现手续费收入", Enums.AccountType.REVENUE, feeMinor, currency));
        }
        ledger.post(Enums.LedgerBizType.ACCOUNT_WITHDRAW, refNo, postings);
    }

    /**
     * 账本的原始口径是「借 - 贷」。资产类借方为正，负债和收入类贷方为正，
     * 所以对外给业务看的余额要取反，否则负债科目会显示成负数，对账时天天被误判成差错。
     */
    public long liabilityBalance(String accountNo) {
        return -ledger.balanceOf(liabilityOf(accountNo));
    }

    /**
     * 手续费收入科目累计余额。
     */
    public long feeRevenueBalance() {
        return -ledger.balanceOf(FEE_REVENUE);
    }

    /**
     * 银行备付金科目余额，用于和真实资金对账。
     */
    public long bankBalance() {
        return ledger.balanceOf(BANK_SIM);
    }

    /**
     * 商户待结算余额合计。
     */
    public long merchantPendingBalance() {
        return -ledger.balanceOf(MERCHANT_PENDING);
    }
}
