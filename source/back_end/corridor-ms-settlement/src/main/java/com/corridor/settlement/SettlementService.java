package com.corridor.settlement;

import com.corridor.common.BizException;
import com.corridor.common.Enums;
import com.corridor.common.IdGen;
import com.corridor.ledger.LedgerService;
import com.corridor.ledger.Posting;
import com.corridor.outbox.OutboxService;
import com.corridor.payment.PaymentAttempt;
import com.corridor.payment.PaymentAttemptRepository;
import com.corridor.payment.PaymentIntent;
import com.corridor.payment.PaymentIntentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * T+N 清算。
 * 渠道不会逐笔打款，而是按日聚合、扣掉渠道费后净额结算；
 * 所以这里做的是「轧差出批次 + 冲销渠道应收 + 冲销应付渠道费」。
 */
@Service
public class SettlementService {

    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

    private final PaymentAttemptRepository attempts;
    private final PaymentIntentRepository intents;
    private final SettlementBatchRepository batches;
    private final SettlementItemRepository items;
    private final LedgerService ledgerService;
    private final OutboxService outbox;

    public SettlementService(PaymentAttemptRepository attempts, PaymentIntentRepository intents,
                             SettlementBatchRepository batches, SettlementItemRepository items,
                             LedgerService ledgerService, OutboxService outbox) {
        this.attempts = attempts;
        this.intents = intents;
        this.batches = batches;
        this.items = items;
        this.ledgerService = ledgerService;
        this.outbox = outbox;
    }

    @Transactional
    public List<SettlementBatch> run(LocalDate settleDate) {
        List<PaymentAttempt> candidates = attempts.findBySettledFalseAndStatusOrderByIdAsc(Enums.AttemptStatus.SUCCEEDED);
        if (candidates.isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "没有待清算的成功交易");
        }

        // 按 渠道 + 结算币种 分组，这是真实清算的最小粒度
        Map<String, List<PaymentAttempt>> groups = new LinkedHashMap<>();
        Map<String, PaymentIntent> intentCache = new LinkedHashMap<>();
        for (PaymentAttempt attempt : candidates) {
            if (attempt.getCreatedAt().toLocalDate().isAfter(settleDate)) {
                continue;
            }
            PaymentIntent intent = intentCache.computeIfAbsent(attempt.getIntentNo(),
                    no -> intents.findByIntentNo(no).orElse(null));
            if (intent == null) {
                continue;
            }
            String key = attempt.getChannelCode() + "|" + intent.getSettleCurrency();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(attempt);
        }

        List<SettlementBatch> created = new ArrayList<>();
        for (Map.Entry<String, List<PaymentAttempt>> entry : groups.entrySet()) {
            String[] parts = entry.getKey().split("\\|");
            String channelCode = parts[0];
            String currency = parts[1];
            List<PaymentAttempt> group = entry.getValue();

            long gross = group.stream().mapToLong(PaymentAttempt::getSettleAmountMinor).sum();
            long channelCost = group.stream().mapToLong(PaymentAttempt::getChannelCostMinor).sum();
            long net = gross - channelCost;

            SettlementBatch batch = new SettlementBatch();
            String baseNo = "STL" + settleDate.toString().replace("-", "") + "-"
                    + channelCode.replace("-", "") + "-" + currency;
            // 同一天同一渠道重复跑批：不是覆盖上一批，而是出「补批」。
            // 上一批已经把当时可结的流水全部结掉了，这一批只装新进来的，两者并存才对得上账
            String batchNo = baseNo;
            int seq = 1;
            while (batches.findByBatchNo(batchNo).isPresent()) {
                batchNo = baseNo + "-" + (++seq);
            }
            batch.setBatchNo(batchNo);
            batch.setChannelCode(channelCode);
            batch.setChannelName(group.getFirst().getChannelName());
            batch.setSettleDate(settleDate);
            batch.setCurrency(currency);
            batch.setGrossMinor(gross);
            batch.setChannelCostMinor(channelCost);
            batch.setNetMinor(net);
            batch.setItemCount(group.size());
            batch.setStatus(Enums.SettlementStatus.PAID);
            batches.save(batch);

            List<Posting> postings = new ArrayList<>();
            postings.add(Posting.debit("A-CASH:PLATFORM:" + currency, "平台备付金",
                    Enums.AccountType.ASSET, net, currency));
            if (channelCost > 0) {
                postings.add(Posting.debit("L-CHANNEL-FEE:" + currency, "应付渠道费（清算冲销）",
                        Enums.AccountType.LIABILITY, channelCost, currency));
            }
            postings.add(Posting.credit("A-RECV:" + channelCode + ":" + currency,
                    "渠道应收（清算冲销）", Enums.AccountType.ASSET, gross, currency));
            ledgerService.post(Enums.LedgerBizType.CHANNEL_SETTLEMENT, batch.getBatchNo(), postings);

            for (PaymentAttempt attempt : group) {
                SettlementItem item = new SettlementItem();
                item.setBatchNo(batch.getBatchNo());
                item.setIntentNo(attempt.getIntentNo());
                item.setAttemptNo(attempt.getAttemptNo());
                item.setGrossMinor(attempt.getSettleAmountMinor());
                item.setChannelCostMinor(attempt.getChannelCostMinor());
                item.setNetMinor(attempt.getSettleAmountMinor() - attempt.getChannelCostMinor());
                items.save(item);

                attempt.setSettled(true);
                attempt.setSettlementBatchNo(batch.getBatchNo());
                attempts.save(attempt);
            }

            outbox.publish("settlement.paid", batch.getBatchNo(),
                    String.format("{\"batchNo\":\"%s\",\"net\":%d,\"currency\":\"%s\"}",
                            batch.getBatchNo(), net, currency));
            log.info("settlement batch created batchNo={} items={} gross={} cost={} net={}",
                    batch.getBatchNo(), group.size(), gross, channelCost, net);
            created.add(batch);
        }
        return created;
    }

    /**
     * 商户出款：把「商户待结算」负债打平，钱真正落到商户银行账户。
     */
    @Transactional
    public PayoutResult payout(String merchantNo, String currency) {
        String accountNo = "L-PAYABLE:" + merchantNo + ":" + currency;
        long payable = -ledgerService.balanceOf(accountNo);
        if (payable <= 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, "商户可结算余额不足：" + payable + " " + currency);
        }

        List<Posting> postings = new ArrayList<>();
        postings.add(Posting.debit(accountNo, "商户待结算:" + merchantNo,
                Enums.AccountType.LIABILITY, payable, currency));
        postings.add(Posting.credit("A-CASH:PLATFORM:" + currency, "平台备付金",
                Enums.AccountType.ASSET, payable, currency));
        String payoutNo = IdGen.next("PYO");
        ledgerService.post(Enums.LedgerBizType.MERCHANT_PAYOUT, payoutNo, postings);
        outbox.publish("merchant.payout", payoutNo,
                String.format("{\"payoutNo\":\"%s\",\"merchantNo\":\"%s\",\"amount\":%d,\"currency\":\"%s\"}",
                        payoutNo, merchantNo, payable, currency));
        return new PayoutResult(payoutNo, merchantNo, currency, payable);
    }

    public List<SettlementBatch> list() {
        return batches.findAllByOrderByIdDesc();
    }

    public List<SettlementItem> itemsOf(String batchNo) {
        return items.findByBatchNoOrderByIdAsc(batchNo);
    }

    public record PayoutResult(String payoutNo, String merchantNo, String currency, long amountMinor) {
    }
}
