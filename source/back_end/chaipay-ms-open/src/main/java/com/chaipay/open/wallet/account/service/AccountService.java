package com.chaipay.open.wallet.account.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.open.gateway.ChaipayProperties;
import com.chaipay.open.wallet.account.dto.AccountOpenDTO;
import com.chaipay.open.wallet.account.dto.AccountTxnPageQueryDTO;
import com.chaipay.open.wallet.account.dto.AccountWalletPayDTO;
import com.chaipay.open.wallet.account.entity.PayAccount;
import com.chaipay.open.wallet.account.entity.PayAccountTxn;
import com.chaipay.open.wallet.account.repository.PayAccountRepository;
import com.chaipay.open.wallet.account.repository.PayAccountTxnRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * 账户主体逻辑：开户、冻结解冻、余额支付、流水查询。
 *
 * <p>这一层只做「钱在账户内部怎么动」，充值、提现各自有独立单据服务，
 * 因为它们是跨系统动作（等银行、等回调），生命周期和账户本身不一样。
 */
@Service
public class AccountService {

    private final PayAccountRepository accounts;
    private final PayAccountTxnRepository txns;
    private final AccountLedger ledger;
    private final ChaipayProperties props;

    public AccountService(PayAccountRepository accounts, PayAccountTxnRepository txns,
                          AccountLedger ledger, ChaipayProperties props) {
        this.accounts = accounts;
        this.txns = txns;
        this.ledger = ledger;
        this.props = props;
    }

    /**
     * 开户。同一主体同币种只开一个户，重复调用直接返回已有账户——
     * 开户接口在真实系统里经常被重试，做成幂等比让运营去删重复户省事。
     */
    @Transactional
    public PayAccount open(AccountOpenDTO req) {
        return accounts.findFirstByOwnerTypeAndOwnerIdAndCurrency(req.ownerType(), req.ownerId(),
                        req.currency() == null ? "CNY" : req.currency())
                .orElseGet(() -> {
                    PayAccount account = new PayAccount();
                    account.setAccountNo(IdGen.next("ACC"));
                    account.setOwnerType(req.ownerType());
                    account.setOwnerId(req.ownerId());
                    account.setOwnerName(req.ownerName());
                    account.setCurrency(req.currency() == null ? "CNY" : req.currency());
                    account.setAvailableMinor(0);
                    account.setFrozenMinor(0);
                    account.setStatus(Enums.PayAccountStatus.ACTIVE);
                    account.setSingleLimitMinor(req.singleLimitMinor() == null
                            ? props.getDefaultSingleLimitMinor() : req.singleLimitMinor());
                    account.setDailyLimitMinor(req.dailyLimitMinor() == null
                            ? props.getDefaultDailyLimitMinor() : req.dailyLimitMinor());
                    return accounts.save(account);
                });
    }

    /**
     * 按账户号取账户，不存在直接抛业务异常。
     */
    public PayAccount require(String accountNo) {
        return accounts.findByAccountNo(accountNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "账户不存在：" + accountNo));
    }

    /**
     * 账户检索：关键字与条数都交给数据库，页面不再拉全量。
     *
     * @param ownerType 主体类型，空则不过滤
     * @param keyword   账户号或主体名，空则不过滤
     * @param limit     返回条数，收敛到 1..500
     * @return 账户
     */
    public List<PayAccount> search(String ownerType, String keyword, int limit) {
        return accounts.search(ownerType, keyword, Math.max(1, Math.min(500, limit)));
    }

    /**
     * 账户列表分页：不再只给前 100 个户。
     *
     * @param ownerType 主体类型，可空
     * @param keyword   关键字，可空
     * @param pageNum   页码
     * @param pageSize  每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<PayAccount> page(String ownerType, String keyword,
                                                               int pageNum, int pageSize) {
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<PayAccount> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(accounts.page(ownerType, keyword, page));
    }

    /** 账户总量与余额合计。 */
    public java.util.Map<String, Object> summary() {
        return accounts.summary();
    }

    /** 内部取前 N 条（仿真等场景不关心总数） */
    public List<PayAccountTxn> txnsOf(String accountNo, int limit) {
        require(accountNo);
        return txns.findByAccountNoOrderByIdDesc(accountNo,
                new Page<>(1, Math.min(Math.max(limit, 1), 200))).getRecords();
    }

    /** 分页查询流水 */
    public PageResult<PayAccountTxn> txnsPage(String accountNo, AccountTxnPageQueryDTO query) {
        require(accountNo);
        return PageResult.of(txns.findByAccountNoOrderByIdDesc(accountNo, query.toPage()));
    }

    /**
     * 冻结：下单先占住钱，支付成功再销账，超时未付就解冻。
     * 不做这一步，同一笔余额可以被两个并发订单同时花掉。
     */
    @Transactional
    public PayAccountTxn freeze(String accountNo, long amountMinor, String bizNo, String remark) {
        if (amountMinor <= 0) {
            throw new BizException("冻结金额必须大于 0");
        }
        PayAccount account = require(accountNo);
        int rows = accounts.freeze(accountNo, amountMinor, Enums.PayAccountStatus.ACTIVE);
        if (rows == 0) {
            throw new BizException("冻结失败：可用余额不足或账户不可用，当前可用 "
                    + account.getAvailableMinor() + " 分");
        }
        return record(accountNo, "FREEZE", "OUT", amountMinor, bizNo, remark == null ? "下单冻结" : remark);
    }

    /**
     * 解冻：冻结余额转回可用，并记一笔流水。
     */
    @Transactional
    public PayAccountTxn unfreeze(String accountNo, long amountMinor, String bizNo, String remark) {
        require(accountNo);
        int rows = accounts.unfreeze(accountNo, amountMinor);
        if (rows == 0) {
            throw new BizException("解冻失败：冻结余额不足，可能存在重复解冻");
        }
        return record(accountNo, "UNFREEZE", "IN", amountMinor, bizNo, remark == null ? "超时释放冻结" : remark);
    }

    /** 直接扣可用余额：用于演示并发扣款。视同一次余额支付，同样要落账本，否则对账立刻差这一笔 */
    @Transactional
    public PayAccountTxn debit(String accountNo, long amountMinor, String bizNo, String remark) {
        PayAccount account = require(accountNo);
        int rows = accounts.debitAvailable(accountNo, amountMinor, Enums.PayAccountStatus.ACTIVE);
        if (rows == 0) {
            throw new BizException("扣款失败：可用余额不足或账户不可用");
        }
        PayAccountTxn txn = record(accountNo, "PAY", "OUT", amountMinor, bizNo, remark == null ? "余额扣款" : remark);
        ledger.pay(accountNo, account.getOwnerName(), amountMinor, account.getCurrency(), bizNo);
        return txn;
    }

    /**
     * 余额支付。先冻结再销账，两步都在一个事务里：
     * 中途抛异常会整体回滚，不会留下「钱冻着但单子没成」的半截状态。
     *
     * <p>outTradeNo 是幂等键，重复提交直接返回首次结果，不会二次扣钱。
     */
    @Transactional
    public WalletPayResult pay(AccountWalletPayDTO req) {
        List<PayAccountTxn> existing = txns.findByBizNo(req.outTradeNo());
        if (!existing.isEmpty()) {
            PayAccount account = require(req.accountNo());
            return new WalletPayResult(req.outTradeNo(), account.getAccountNo(),
                    existing.getFirst().getTxnNo(), req.amountMinor(), "REPEATED",
                    account.getAvailableMinor(), account.getFrozenMinor());
        }

        PayAccount account = require(req.accountNo());
        if (!Enums.PayAccountStatus.ACTIVE.equals(account.getStatus())) {
            throw new BizException("账户状态为 " + account.getStatus() + "，不能支付");
        }
        checkSingleLimit(account, req.amountMinor());

        if (accounts.freeze(account.getAccountNo(), req.amountMinor(),
                Enums.PayAccountStatus.ACTIVE) == 0) {
            throw new BizException("余额不足：当前可用 " + account.getAvailableMinor() + " 分");
        }
        record(account.getAccountNo(), "FREEZE", "OUT", req.amountMinor(), req.outTradeNo(), "余额支付预冻结");

        if (accounts.debitFrozen(account.getAccountNo(), req.amountMinor()) == 0) {
            throw new BizException("支付失败：冻结余额不足");
        }
        PayAccountTxn txn = record(account.getAccountNo(), "PAY", "OUT", req.amountMinor(), req.outTradeNo(),
                req.subject() == null ? "余额支付" : req.subject());

        ledger.pay(account.getAccountNo(), account.getOwnerName(), req.amountMinor(), account.getCurrency(),
                req.outTradeNo());

        PayAccount fresh = require(account.getAccountNo());
        return new WalletPayResult(req.outTradeNo(), fresh.getAccountNo(), txn.getTxnNo(), req.amountMinor(),
                "SUCCESS", fresh.getAvailableMinor(), fresh.getFrozenMinor());
    }

    private void checkSingleLimit(PayAccount account, long amountMinor) {
        if (account.getSingleLimitMinor() > 0 && amountMinor > account.getSingleLimitMinor()) {
            throw new BizException("超过单笔限额：本笔 " + amountMinor + " 分，限额 "
                    + account.getSingleLimitMinor() + " 分");
        }
    }

    /**
     * 记流水前重新读一次账户拿变动后余额。不清缓存会读到更新前的值，
     * 流水里的「变动后余额」就会全错，对账时只能人工比对。
     */
    PayAccountTxn record(String accountNo, String bizType, String direction, long amountMinor,
                         String bizNo, String remark) {
        PayAccount fresh = require(accountNo);
        PayAccountTxn txn = new PayAccountTxn();
        txn.setTxnNo(IdGen.next("ATX"));
        txn.setAccountNo(accountNo);
        txn.setBizType(bizType);
        txn.setDirection(direction);
        txn.setAmountMinor(amountMinor);
        txn.setAvailableAfterMinor(fresh.getAvailableMinor());
        txn.setFrozenAfterMinor(fresh.getFrozenMinor());
        txn.setBizNo(bizNo);
        txn.setRemark(remark);
        return txns.save(txn);
    }

    public record WalletPayResult(String outTradeNo, String accountNo, String txnNo, long amountMinor,
                                  String status, long availableAfterMinor, long frozenAfterMinor) {
    }
}
