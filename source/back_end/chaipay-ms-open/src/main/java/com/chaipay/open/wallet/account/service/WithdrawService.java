package com.chaipay.open.wallet.account.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.FinanceMath;
import com.chaipay.common.util.IdGen;
import com.chaipay.open.gateway.ChaipayProperties;
import com.chaipay.open.wallet.account.dto.WithdrawPageQueryDTO;
import com.chaipay.open.wallet.account.entity.PayAccount;
import com.chaipay.open.wallet.account.entity.PayAccountTxn;
import com.chaipay.open.wallet.account.entity.PayWithdrawOrder;
import com.chaipay.open.wallet.account.repository.PayAccountRepository;
import com.chaipay.open.wallet.account.repository.PayWithdrawOrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 提现（出金）。和充值相反，钱往外走，风险点全在「在途」这段时间：
 * 受理了但银行没出款、出款了但回执丢了、失败了钱退到哪个口袋。
 *
 * <p>口径：受理时本金从可用挪到冻结，手续费当场确认收入；出款成功本金销账；
 * 出款失败本金和手续费一起原路退回。绝不允许「先扣钱再报错」这种只进不出的做法。
 */
@Service
public class WithdrawService {

    private static final Logger log = LoggerFactory.getLogger(WithdrawService.class);

    private final PayWithdrawOrderRepository orders;
    private final PayAccountRepository accounts;
    private final AccountService accountService;
    private final AccountLedger ledger;
    private final ChaipayProperties props;

    public WithdrawService(PayWithdrawOrderRepository orders, PayAccountRepository accounts,
                           AccountService accountService, AccountLedger ledger, ChaipayProperties props) {
        this.orders = orders;
        this.accounts = accounts;
        this.accountService = accountService;
        this.ledger = ledger;
        this.props = props;
    }

    /**
     * 提现申请：校验可用余额与单笔限额，冻结资金后生成出款单。
     */
    @Transactional
    public PayWithdrawOrder apply(String accountNo, long amountMinor, String bankCardNo) {
        if (amountMinor <= 0) {
            throw new BizException("提现金额必须大于 0");
        }
        PayAccount account = accountService.require(accountNo);
        if (!Enums.PayAccountStatus.ACTIVE.equals(account.getStatus())) {
            throw new BizException("账户状态为 " + account.getStatus() + "，不能提现");
        }
        if (account.getSingleLimitMinor() > 0 && amountMinor > account.getSingleLimitMinor()) {
            throw new BizException("超过单笔限额：" + account.getSingleLimitMinor() + " 分");
        }

        long fee = Math.max(props.getWithdrawFeeMinMinor(),
                FinanceMath.bpsOf(amountMinor, props.getWithdrawFeeBps()));
        long total = amountMinor + fee;
        if (account.getAvailableMinor() < total) {
            throw new BizException("可用余额不足：需 " + total + " 分（含手续费 " + fee + " 分），当前可用 "
                    + account.getAvailableMinor() + " 分");
        }

        int rows = accounts.withdrawApply(accountNo, amountMinor, total,
                Enums.PayAccountStatus.ACTIVE);
        if (rows == 0) {
            throw new BizException("提现受理失败：余额不足或账户不可用，可能存在并发提现");
        }

        PayWithdrawOrder order = new PayWithdrawOrder();
        order.setWithdrawNo(IdGen.next("WDR"));
        order.setAccountNo(accountNo);
        order.setAmountMinor(amountMinor);
        order.setFeeMinor(fee);
        order.setCurrency(account.getCurrency());
        order.setStatus(Enums.WithdrawStatus.APPLIED);
        order.setArriveDate(LocalDate.now().plusDays(props.getWithdrawArriveDays()));
        order.setChannelTxnNo("CARD-" + bankCardNo.substring(Math.max(0, bankCardNo.length() - 4)));
        orders.save(order);

        if (fee > 0) {
            accountService.record(accountNo, "WITHDRAW_FEE", "OUT", fee, order.getWithdrawNo(), "提现手续费");
            ledger.withdrawFee(accountNo, account.getOwnerName(), fee, account.getCurrency(),
                    order.getWithdrawNo() + "-FEE", false);
        }
        log.info("提现受理 withdrawNo={} amount={} fee={} arriveDate={}", order.getWithdrawNo(), amountMinor, fee,
                order.getArriveDate());
        return order;
    }

    /** 模拟银行处理中。真实环境这步是渠道异步回执，我们只留个状态位方便演示。 */
    @Transactional
    public PayWithdrawOrder processing(String withdrawNo) {
        PayWithdrawOrder order = get(withdrawNo);
        orders.markProcessing(withdrawNo, Enums.WithdrawStatus.PROCESSING, Enums.WithdrawStatus.APPLIED);
        return get(withdrawNo);
    }

    /**
     * 银行出款成功：扣减冻结金额，出款单完成。
     */
    @Transactional
    public PayWithdrawOrder settle(String withdrawNo) {
        PayWithdrawOrder order = get(withdrawNo);
        int rows = orders.finish(withdrawNo, Enums.WithdrawStatus.SUCCESS, order.getChannelTxnNo(),
                LocalDateTime.now(), List.of(Enums.WithdrawStatus.APPLIED, Enums.WithdrawStatus.PROCESSING));
        if (rows == 0) {
            PayWithdrawOrder latest = get(withdrawNo);
            if (Enums.WithdrawStatus.SUCCESS == latest.getStatus()) {
                return latest;
            }
            throw new BizException("提现单状态为 " + latest.getStatus() + "，不能出款");
        }

        PayAccount account = accountService.require(order.getAccountNo());
        if (accounts.withdrawSettle(order.getAccountNo(), order.getAmountMinor()) == 0) {
            throw new BizException("出款失败：冻结余额不足，账户流水与订单不一致");
        }
        PayAccountTxn txn = accountService.record(order.getAccountNo(), "WITHDRAW", "OUT",
                order.getAmountMinor(), withdrawNo, "提现出款");
        ledger.withdraw(order.getAccountNo(), account.getOwnerName(), order.getAmountMinor(),
                order.getCurrency(), withdrawNo);
        log.info("提现出款成功 withdrawNo={} amount={} txn={}", withdrawNo, order.getAmountMinor(),
                txn.getTxnNo());
        return get(withdrawNo);
    }

    /**
     * 银行退票：冻结金额退回可用余额，手续费一并冲回。
     */
    @Transactional
    public PayWithdrawOrder fail(String withdrawNo, String reason) {
        PayWithdrawOrder order = get(withdrawNo);
        int rows = orders.finish(withdrawNo, Enums.WithdrawStatus.FAILED, order.getChannelTxnNo(),
                LocalDateTime.now(), List.of(Enums.WithdrawStatus.APPLIED, Enums.WithdrawStatus.PROCESSING));
        if (rows == 0) {
            PayWithdrawOrder latest = get(withdrawNo);
            if (Enums.WithdrawStatus.FAILED == latest.getStatus()) {
                return latest;
            }
            throw new BizException("提现单状态为 " + latest.getStatus() + "，不能置为失败");
        }
        accounts.withdrawFail(order.getAccountNo(), order.getAmountMinor(),
                order.getAmountMinor() + order.getFeeMinor());

        if (order.getFeeMinor() > 0) {
            accountService.record(order.getAccountNo(), "WITHDRAW_REFUND", "IN", order.getFeeMinor(),
                    withdrawNo, "出款失败退回手续费");
            ledger.withdrawFee(order.getAccountNo(), accountService.require(order.getAccountNo()).getOwnerName(),
                    order.getFeeMinor(), order.getCurrency(), withdrawNo + "-FEE-REV", true);
        }
        log.info("提现出款失败，资金已退回 withdrawNo={} reason={}", withdrawNo, reason);
        return get(withdrawNo);
    }

    /**
     * 按出款单号取单。
     */
    public PayWithdrawOrder get(String withdrawNo) {
        return orders.findByWithdrawNo(withdrawNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "提现单不存在：" + withdrawNo));
    }

    /**
     * 出款单分页查询。
     */
    public PageResult<PayWithdrawOrder> list(WithdrawPageQueryDTO query) {
        String accountNo = query.getAccountNo();
        IPage<PayWithdrawOrder> page = accountNo == null || accountNo.isBlank()
                ? orders.findAllByOrderByIdDesc(query.toPage())
                : orders.findByAccountNoOrderByIdDesc(accountNo, query.toPage());
        return PageResult.of(page);
    }
}
