package com.chaipay.settlement.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.entity.LedgerAccount;
import com.chaipay.ledger.entity.LedgerEntry;
import com.chaipay.ledger.mapper.LedgerEntryMapper;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.payment.entity.PaymentAttempt;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentAttemptRepository;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.settlement.entity.PayoutSchedule;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.entity.SettlementItem;
import com.chaipay.settlement.repository.PayoutScheduleRepository;
import com.chaipay.settlement.repository.SettlementBatchRepository;
import com.chaipay.settlement.repository.SettlementItemRepository;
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
    private final LedgerEntryMapper entries;
    private final OutboxService outbox;
    private final PayoutScheduleRepository schedules;

    public SettlementService(PaymentAttemptRepository attempts, PaymentIntentRepository intents,
                             SettlementBatchRepository batches, SettlementItemRepository items,
                             LedgerService ledgerService, LedgerEntryMapper entries, OutboxService outbox,
                             PayoutScheduleRepository schedules) {
        this.attempts = attempts;
        this.intents = intents;
        this.batches = batches;
        this.items = items;
        this.ledgerService = ledgerService;
        this.entries = entries;
        this.outbox = outbox;
        this.schedules = schedules;
    }

    /**
     * 跑清算批：把可结算交易按商户与币种汇总成批次。
     */
    @Transactional
    public List<SettlementBatch> run(LocalDate settleDate) {
        List<PaymentAttempt> candidates = attempts.findBySettledFalseAndStatusOrderByIdAsc(Enums.AttemptStatus.SUCCEEDED);
        if (candidates.isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "没有待清算的成功交易");
        }

        // 结算政策决定「哪些流水今天可结」：T+1 的通道，今天的交易要等到明天
        int delayDays = schedules.findByScopeAndStatusOrderByIdDesc(
                        Enums.ScheduleScope.GLOBAL, Enums.ScheduleStatus.ENABLED).stream()
                .findFirst().map(PayoutSchedule::settleDelayDays).orElse(0);
        LocalDate cutoff = settleDate.minusDays(delayDays);

        // 按 渠道 + 结算币种 分组，这是真实清算的最小粒度
        Map<String, List<PaymentAttempt>> groups = new LinkedHashMap<>();
        Map<String, PaymentIntent> intentCache = new LinkedHashMap<>();
        for (PaymentAttempt attempt : candidates) {
            if (attempt.getCreatedAt().toLocalDate().isAfter(cutoff)) {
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

        if (groups.isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    "按当前结算政策（T+" + delayDays + "）没有可结流水，全部顺延至下个周期");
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

            List<PostingDTO> postings = new ArrayList<>();
            postings.add(PostingDTO.debit("A-CASH:PLATFORM:" + currency, "平台备付金",
                    Enums.AccountType.ASSET, net, currency));
            if (channelCost > 0) {
                postings.add(PostingDTO.debit("L-CHANNEL-FEE:" + currency, "应付渠道费（清算冲销）",
                        Enums.AccountType.LIABILITY, channelCost, currency));
            }
            postings.add(PostingDTO.credit("A-RECV:" + channelCode + ":" + currency,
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

        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit(accountNo, "商户待结算:" + merchantNo,
                Enums.AccountType.LIABILITY, payable, currency));
        postings.add(PostingDTO.credit("A-CASH:PLATFORM:" + currency, "平台备付金",
                Enums.AccountType.ASSET, payable, currency));
        String payoutNo = IdGen.next("PYO");
        ledgerService.post(Enums.LedgerBizType.MERCHANT_PAYOUT, payoutNo, postings);
        outbox.publish("merchant.payout", payoutNo,
                String.format("{\"payoutNo\":\"%s\",\"merchantNo\":\"%s\",\"amount\":%d,\"currency\":\"%s\"}",
                        payoutNo, merchantNo, payable, currency));
        return new PayoutResult(payoutNo, merchantNo, currency, payable);
    }

    /**
     * 清算批次列表。
     */
    public List<SettlementBatch> list() {
        return batches.findAllByOrderByIdDesc();
    }

    /**
     * 批次明细。
     */
    public List<SettlementItem> itemsOf(String batchNo) {
        return items.findByBatchNoOrderByIdAsc(batchNo);
    }

    /**
     * 待打款：商户待结算账户是负债，贷方余额（负数）就是平台还欠商户的钱。
     * 这里不做汇总口径的臆测，直接按账户名拆出商户号与币种。
     */
    public List<PayableRow> payables() {
        List<PayableRow> rows = new ArrayList<>();
        for (LedgerAccount account : ledgerService.accounts()) {
            if (!account.getAccountNo().startsWith("L-PAYABLE:")) {
                continue;
            }
            long balance = ledgerService.balanceOf(account.getAccountNo());
            if (balance >= 0) {
                continue;
            }
            String[] parts = account.getAccountNo().split(":");
            String merchantNo = parts.length > 1 ? parts[1] : "";
            String currency = parts.length > 2 ? parts[2] : account.getCurrency();
            String name = account.getName() == null ? merchantNo : account.getName().replaceFirst("商户待结算:", "");
            rows.add(new PayableRow(account.getAccountNo(), merchantNo, name, currency, -balance));
        }
        return rows;
    }

    /**
     * 结算单：批次是渠道视角（一个渠道一天一批），商户要看的是同一批里「我这一份」。
     * 所以按 batchNo + merchantNo 再聚合一层，不建新表。
     */
    public List<StatementRow> statements() {
        List<StatementRow> rows = new ArrayList<>();
        Map<String, PaymentIntent> cache = new LinkedHashMap<>();
        for (SettlementBatch batch : batches.findAllByOrderByIdDesc()) {
            Map<String, long[]> agg = new LinkedHashMap<>();
            Map<String, String> names = new LinkedHashMap<>();
            for (SettlementItem item : items.findByBatchNoOrderByIdAsc(batch.getBatchNo())) {
                PaymentIntent intent = cache.computeIfAbsent(item.getIntentNo(),
                        no -> intents.findByIntentNo(no).orElse(null));
                if (intent == null) {
                    continue;
                }
                long[] v = agg.computeIfAbsent(intent.getMerchantNo(), k -> new long[4]);
                v[0] += item.getGrossMinor();
                v[1] += item.getChannelCostMinor();
                v[2] += item.getNetMinor();
                v[3] += 1;
                names.put(intent.getMerchantNo(), intent.getMerchantName());
            }
            for (Map.Entry<String, long[]> entry : agg.entrySet()) {
                long[] v = entry.getValue();
                rows.add(new StatementRow(batch.getBatchNo(), batch.getSettleDate(), batch.getChannelCode(),
                        entry.getKey(), names.get(entry.getKey()), batch.getCurrency(),
                        v[0], v[1], v[2], (int) v[3]));
                if (rows.size() >= 500) {
                    return rows;
                }
            }
        }
        return rows;
    }

    /** 打款记录。账本里只有 MERCHANT_PAYOUT 分录，没有单独的打款表，页面口径以此为准 */
    public List<PayoutRow> payouts() {
        return entries.selectList(Wrappers.<LedgerEntry>lambdaQuery()
                        .eq(LedgerEntry::getBizType, Enums.LedgerBizType.MERCHANT_PAYOUT)
                        .orderByDesc(LedgerEntry::getId))
                .stream()
                .filter(e -> e.getDirection() == Enums.Direction.DEBIT)
                .limit(200)
                .map(e -> {
                    String[] parts = e.getAccountNo().split(":");
                    String merchantNo = parts.length > 1 ? parts[1] : "";
                    return new PayoutRow(e.getRefNo(), merchantNo, e.getCurrency(), e.getAmountMinor(), e.getCreatedAt());
                })
                .toList();
    }

    public record PayableRow(String accountNo, String merchantNo, String merchantName,
                             String currency, long payableMinor) {
    }

    public record StatementRow(String batchNo, LocalDate settleDate, String channelCode,
                               String merchantNo, String merchantName, String currency,
                               long grossMinor, long channelCostMinor, long netMinor, int itemCount) {
    }

    public record PayoutRow(String payoutNo, String merchantNo, String currency,
                            long amountMinor, java.time.LocalDateTime createdAt) {
    }

    public record PayoutResult(String payoutNo, String merchantNo, String currency, long amountMinor) {
    }
}
