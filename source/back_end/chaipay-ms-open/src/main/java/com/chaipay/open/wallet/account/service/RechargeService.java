package com.chaipay.open.wallet.account.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.open.gateway.ChaipayProperties;
import com.chaipay.open.wallet.account.dto.RechargePageQueryDTO;
import com.chaipay.open.wallet.account.entity.PayAccount;
import com.chaipay.open.wallet.account.entity.PayAccountTxn;
import com.chaipay.open.wallet.account.entity.PayRechargeOrder;
import com.chaipay.open.wallet.account.repository.PayAccountRepository;
import com.chaipay.open.wallet.account.repository.PayRechargeOrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 充值（入金）。这类接口的风险点几乎都不在「加钱」这一步，而在入口：
 * 同一笔回调重复到达、回调迟到、金额被改小、拿别人的回调给这个账户入账。
 * 所以这里四道闸：单笔限额、日累计限额、状态 CAS、渠道流水号留痕。
 */
@Service
public class RechargeService {

    private static final Logger log = LoggerFactory.getLogger(RechargeService.class);

    private final PayRechargeOrderRepository orders;
    private final PayAccountRepository accounts;
    private final AccountService accountService;
    private final AccountLedger ledger;
    private final ChaipayProperties props;

    public RechargeService(PayRechargeOrderRepository orders, PayAccountRepository accounts,
                           AccountService accountService, AccountLedger ledger, ChaipayProperties props) {
        this.orders = orders;
        this.accounts = accounts;
        this.accountService = accountService;
        this.ledger = ledger;
        this.props = props;
    }

    /**
     * 创建充值单，等待买家付款。
     */
    @Transactional
    public PayRechargeOrder create(String accountNo, long amountMinor, String channel) {
        if (amountMinor <= 0) {
            throw new BizException("充值金额必须大于 0");
        }
        PayAccount account = accountService.require(accountNo);
        if (!Enums.PayAccountStatus.ACTIVE.equals(account.getStatus())) {
            throw new BizException("账户状态为 " + account.getStatus() + "，不能充值");
        }
        if (account.getSingleLimitMinor() > 0 && amountMinor > account.getSingleLimitMinor()) {
            throw new BizException("超过单笔限额：" + account.getSingleLimitMinor() + " 分");
        }

        LocalDate today = LocalDate.now();
        long usedToday = orders.sumSuccessBetween(accountNo, Enums.RechargeStatus.SUCCESS,
                today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        if (account.getDailyLimitMinor() > 0 && usedToday + amountMinor > account.getDailyLimitMinor()) {
            throw new BizException("超过日累计限额：" + account.getDailyLimitMinor() + " 分，今日已入金 "
                    + usedToday + " 分");
        }

        PayRechargeOrder order = new PayRechargeOrder();
        order.setRechargeNo(IdGen.next("RCH"));
        order.setAccountNo(accountNo);
        order.setAmountMinor(amountMinor);
        order.setCurrency(account.getCurrency());
        order.setChannel(channel == null ? "BANK_SIM" : channel);
        order.setStatus(Enums.RechargeStatus.PENDING);
        order.setExpireAt(LocalDateTime.now().plusMinutes(props.getRechargeExpireMinutes()));
        return orders.save(order);
    }

    /**
     * 入金确认。幂等靠 markSuccess 的条件更新：只有 PENDING 且没过期的单能翻成 SUCCESS。
     * 重复回调拿到 0 行，直接按「已处理」返回，不重复加钱也不报错——报错会让渠道一直重试。
     */
    @Transactional
    public PayRechargeOrder confirm(String rechargeNo, String channelTxnNo) {
        if (channelTxnNo == null || channelTxnNo.isBlank()) {
            throw new BizException("渠道流水号不能为空");
        }
        PayRechargeOrder order = orders.findByRechargeNo(rechargeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "充值单不存在：" + rechargeNo));

        int rows = orders.markSuccess(rechargeNo, channelTxnNo, LocalDateTime.now(),
                Enums.RechargeStatus.PENDING, Enums.RechargeStatus.SUCCESS);
        if (rows == 0) {
            PayRechargeOrder latest = orders.findByRechargeNo(rechargeNo).orElseThrow();
            if (Enums.RechargeStatus.SUCCESS == latest.getStatus()) {
                log.info("充值重复回调，按幂等处理 rechargeNo={} channelTxnNo={}", rechargeNo, channelTxnNo);
                return latest;
            }
            throw new BizException("充值单状态为 " + latest.getStatus() + "，已关闭或已过期，不能入账");
        }

        PayAccount account = accountService.require(order.getAccountNo());
        int credited = accounts.creditAvailable(order.getAccountNo(), order.getAmountMinor(),
                Enums.PayAccountStatus.ACTIVE);
        if (credited == 0) {
            throw new BizException("入账失败：账户不可用（可能已冻结或关闭）");
        }
        PayAccountTxn txn = accountService.record(order.getAccountNo(), "RECHARGE", "IN",
                order.getAmountMinor(), rechargeNo, "充值入金-" + order.getChannel());
        ledger.recharge(order.getAccountNo(), account.getOwnerName(), order.getAmountMinor(),
                order.getCurrency(), rechargeNo);
        log.info("充值入账成功 rechargeNo={} account={} amount={} txn={}", rechargeNo, order.getAccountNo(),
                order.getAmountMinor(), txn.getTxnNo());
        return orders.findByRechargeNo(rechargeNo).orElseThrow();
    }

    /**
     * 关闭未支付的充值单。
     */
    @Transactional
    public PayRechargeOrder close(String rechargeNo, String reason) {
        PayRechargeOrder order = orders.findByRechargeNo(rechargeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "充值单不存在：" + rechargeNo));
        if (Enums.RechargeStatus.SUCCESS == order.getStatus()) {
            throw new BizException("已入金的充值单不能关闭");
        }
        orders.closePending(rechargeNo, reason == null ? "人工关单" : reason,
                Enums.RechargeStatus.PENDING, Enums.RechargeStatus.CLOSED);
        return orders.findByRechargeNo(rechargeNo).orElseThrow();
    }

    /**
     * 按充值单号取单。
     */
    public PayRechargeOrder get(String rechargeNo) {
        return orders.findByRechargeNo(rechargeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "充值单不存在：" + rechargeNo));
    }

    /**
     * 充值单分页查询。
     */
    public PageResult<PayRechargeOrder> list(RechargePageQueryDTO query) {
        String accountNo = query.getAccountNo();
        IPage<PayRechargeOrder> page = accountNo == null || accountNo.isBlank()
                ? orders.findAllByOrderByIdDesc(query.toPage())
                : orders.findByAccountNoOrderByIdDesc(accountNo, query.toPage());
        return PageResult.of(page);
    }

    /**
     * 超时关单。扫描间隔别设太长，否则「关单前一刻回调到账」的窗口会很大；
     * 也别指望这里兜住所有超时——确认接口自己会校验 expireAt，双保险。
     */
    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void closeExpired() {
        List<PayRechargeOrder> expired = orders.findByStatusAndExpireAtBefore(
                Enums.RechargeStatus.PENDING, LocalDateTime.now());
        for (PayRechargeOrder order : expired) {
            if (orders.closePending(order.getRechargeNo(), "超时未支付",
                    Enums.RechargeStatus.PENDING, Enums.RechargeStatus.CLOSED) > 0) {
                log.info("充值单超时关单 rechargeNo={}", order.getRechargeNo());
            }
        }
    }
}
