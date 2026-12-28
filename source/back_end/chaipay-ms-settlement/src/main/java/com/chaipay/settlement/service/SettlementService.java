package com.chaipay.settlement.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.ledger.dto.PostingDTO;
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
    private final com.chaipay.channel.chaibank.ChaiBankService chaiBank;
    private final com.chaipay.channel.chaibank.ChaiBankProperties chaiBankProperties;
    private final ClearingFileService clearingFiles;
    private final SettlementStatementService statements;
    private final SettlementCalendarService calendars;

    public SettlementService(PaymentAttemptRepository attempts, PaymentIntentRepository intents,
                             SettlementBatchRepository batches, SettlementItemRepository items,
                             LedgerService ledgerService, LedgerEntryMapper entries, OutboxService outbox,
                             PayoutScheduleRepository schedules,
                             com.chaipay.channel.chaibank.ChaiBankService chaiBank,
                             com.chaipay.channel.chaibank.ChaiBankProperties chaiBankProperties,
                             ClearingFileService clearingFiles, SettlementStatementService statements,
                             SettlementCalendarService calendars) {
        this.attempts = attempts;
        this.intents = intents;
        this.batches = batches;
        this.items = items;
        this.ledgerService = ledgerService;
        this.entries = entries;
        this.outbox = outbox;
        this.schedules = schedules;
        this.chaiBank = chaiBank;
        this.chaiBankProperties = chaiBankProperties;
        this.clearingFiles = clearingFiles;
        this.statements = statements;
        this.calendars = calendars;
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
        PayoutSchedule policy = schedules.findByScopeAndStatusOrderByIdDesc(
                        Enums.ScheduleScope.GLOBAL, Enums.ScheduleStatus.ENABLED).stream()
                .findFirst().orElse(null);
        int delayDays = policy == null ? 0 : policy.settleDelayDays();
        // 节假日顺延：政策显式配置 holidayRule 时才生效；无政策保持 NONE，演示行为不变
        Enums.HolidayRule rule = policy == null || policy.getHolidayRule() == null
                ? Enums.HolidayRule.NONE : policy.getHolidayRule();
        LocalDate effectiveSettleDate = calendars.settleDate(settleDate, rule);
        LocalDate cutoff = effectiveSettleDate.minusDays(delayDays);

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
            batch.setStatus(Enums.SettlementStatus.CREATED);
            batches.save(batch);

            for (PaymentAttempt attempt : group) {
                SettlementItem item = new SettlementItem();
                item.setBatchNo(batch.getBatchNo());
                item.setIntentNo(attempt.getIntentNo());
                item.setAttemptNo(attempt.getAttemptNo());
                item.setGrossMinor(attempt.getSettleAmountMinor());
                item.setChannelCostMinor(attempt.getChannelCostMinor());
                item.setNetMinor(attempt.getSettleAmountMinor() - attempt.getChannelCostMinor());
                items.save(item);
            }

            log.info("settlement batch created batchNo={} items={} gross={} cost={} net={}",
                     batch.getBatchNo(), group.size(), gross, channelCost, net);
            created.add(batch);
        }
        // 生成后立即走一遍状态机：确认净额 → 银行入账 → 平台记账。
        // 任何一步没过就停在中间态，由 SettlementAdvanceJob 继续推进
        for (SettlementBatch batch : created) {
            advance(batch.getBatchNo());
        }
        List<SettlementBatch> result = new ArrayList<>();
        for (SettlementBatch batch : created) {
            result.add(requireBatch(batch.getBatchNo()));
        }
        return result;
    }

    /**
     * 按状态推进一批：CREATED → CONFIRMED → BANK_CREDITED → PAID。
     *
     * <p>幂等：已经是 PAID 的直接返回；中间态失败只记 failReason，不抛异常，
     * 让后台任务下一轮接着推，避免一次网络抖动把整批清算打死。
     *
     * @param batchNo 批次号
     * @return 推进后的批次
     */
    @Transactional
    public SettlementBatch advance(String batchNo) {
        SettlementBatch batch = requireBatch(batchNo);
        if (batch.getStatus() == Enums.SettlementStatus.PAID) {
            return batch;
        }
        if (batch.getStatus() == Enums.SettlementStatus.CREATED) {
            batch.setStatus(Enums.SettlementStatus.CONFIRMED);
            batch.setConfirmedAt(java.time.LocalDateTime.now());
            batch.setFailReason(null);
            batches.updateById(batch);
            log.info("settlement confirmed batchNo={} net={} {}", batchNo, batch.getNetMinor(), batch.getCurrency());
        }
        if (batch.getStatus() == Enums.SettlementStatus.CONFIRMED) {
            creditBank(batch);
        }
        if (batch.getStatus() == Enums.SettlementStatus.BANK_CREDITED) {
            postLedger(batch);
        }
        return requireBatch(batchNo);
    }

    /**
     * 第二本账：净额进银行备付金户。银行未启用时视为单账模式，直接跳过这一步。
     *
     * @param batch 批次
     */
    private void creditBank(SettlementBatch batch) {
        // 清算文件三段：批次确认净额即下发（SENT），文件号与批次号同名，银行侧可按同名指令号追溯
        clearingFiles.dispatch(batch);
        if (!chaiBank.enabled()) {
            batch.setStatus(Enums.SettlementStatus.BANK_CREDITED);
            batch.setFailReason("未启用银行对接，按单账模式清算（清算文件已下发，待银行回执）");
            batches.updateById(batch);
            return;
        }
        boolean ok = chaiBank.creditSettlement(batch.getBatchNo(), batch.getCurrency(), batch.getNetMinor());
        if (!ok) {
            batch.setFailReason("银行入账未确认，等待重试");
            batches.updateById(batch);
            log.warn("settlement bank credit pending batchNo={} net={}", batch.getBatchNo(), batch.getNetMinor());
            return;
        }
        // 银行入账成功：补齐投递与回执两段，形成 SENT → ACKED 的证据链
        clearingFiles.onBankCredited(batch, "BANK-" + batch.getBatchNo());
        batch.setStatus(Enums.SettlementStatus.BANK_CREDITED);
        batch.setBankCreditedAt(java.time.LocalDateTime.now());
        batch.setBankAccountNo(chaiBankProperties.settleAccount());
        batch.setFailReason(null);
        batches.updateById(batch);
        log.info("settlement bank credited batchNo={} account={}", batch.getBatchNo(), batch.getBankAccountNo());
    }

    /**
     * 第一本账：平台记账并把明细置为已清算，此后商户待结算可结。
     *
     * @param batch 批次
     */
    private void postLedger(SettlementBatch batch) {
        String currency = batch.getCurrency();
        long gross = batch.getGrossMinor();
        long channelCost = batch.getChannelCostMinor();
        long net = batch.getNetMinor();
        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit("A-CASH:PLATFORM:" + currency, "平台备付金",
                Enums.AccountType.ASSET, net, currency));
        if (channelCost > 0) {
            postings.add(PostingDTO.debit("L-CHANNEL-FEE:" + currency, "应付渠道费（清算冲销）",
                    Enums.AccountType.LIABILITY, channelCost, currency));
        }
        postings.add(PostingDTO.credit("A-RECV:" + batch.getChannelCode() + ":" + currency,
                "渠道应收（清算冲销）", Enums.AccountType.ASSET, gross, currency));
        ledgerService.post(Enums.LedgerBizType.CHANNEL_SETTLEMENT, batch.getBatchNo(), postings);

        for (SettlementItem item : items.findByBatchNoOrderByIdAsc(batch.getBatchNo())) {
            PaymentAttempt attempt = attempts.findByAttemptNo(item.getAttemptNo()).orElse(null);
            if (attempt == null || attempt.isSettled()) {
                continue;
            }
            attempt.setSettled(true);
            attempt.setSettlementBatchNo(batch.getBatchNo());
            attempts.save(attempt);
        }

        batch.setStatus(Enums.SettlementStatus.PAID);
        batch.setPaidAt(java.time.LocalDateTime.now());
        batch.setFailReason(null);
        batches.updateById(batch);

        // 结算单落表冻结：批次记账完成后把「批次 × 商户」的净额口径固定下来，历史可复核
        freezeStatements(batch);

        outbox.publish("settlement.paid", batch.getBatchNo(),
                String.format("{\"batchNo\":\"%s\",\"net\":%d,\"currency\":\"%s\"}",
                        batch.getBatchNo(), net, currency));
        log.info("settlement paid batchNo={} net={} {}", batch.getBatchNo(), net, currency);
    }

    /** 按商户聚合本批次明细净额，逐商户冻结结算单；幂等键含批次号，重复推进不重复落单。 */
    private void freezeStatements(SettlementBatch batch) {
        Map<String, Long> byMerchant = new LinkedHashMap<>();
        for (SettlementItem item : items.findByBatchNoOrderByIdAsc(batch.getBatchNo())) {
            String merchantNo = intents.findByIntentNo(item.getIntentNo())
                    .map(PaymentIntent::getMerchantNo).orElse(null);
            if (merchantNo == null) {
                continue;
            }
            byMerchant.merge(merchantNo, item.getNetMinor(), Long::sum);
        }
        for (Map.Entry<String, Long> e : byMerchant.entrySet()) {
            String key = batch.getBatchNo() + ":" + e.getKey() + ":" + batch.getCurrency();
            statements.freeze(key, e.getKey(), batch.getSettleDate(), batch.getSettleDate(),
                    batch.getCurrency(), e.getValue());
        }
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
     * 清算批次分页：三千多批不该整份下发，页码与条数交给数据库。
     *
     * @param pageNum  页码，从 1 开始
     * @param pageSize 每条条数，1~200
     * @return 分页结果
     */
    public PageResult<SettlementBatch> page(int pageNum, int pageSize) {
        Page<SettlementBatch> page = new Page<>(Math.max(1, pageNum), Math.max(1, Math.min(200, pageSize)));
        return PageResult.of(batches.selectPage(page,
                Wrappers.<SettlementBatch>lambdaQuery().orderByDesc(SettlementBatch::getId)));
    }

    /**
     * 按批次号取批次，深链与抽屉用。
     *
     * @param batchNo 批次号
     * @return 批次
     */
    public SettlementBatch requireBatch(String batchNo) {
        return batches.findByBatchNo(batchNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "批次不存在：" + batchNo));
    }

    /**
     * 批次明细。
     */
    public List<SettlementItem> itemsOf(String batchNo) {
        return items.findByBatchNoOrderByIdAsc(batchNo);
    }

    /**
     * 待打款：商户待结算账户是负债，余额即平台还欠商户的钱。
     * 这里不做汇总口径的臆测，直接按账户名拆出商户号与币种。
     *
     * <p>余额由账本一次联表聚合给出，不再逐个科目查余额——六千多个科目逐个查要六秒。
     */
    public List<PayableRow> payables() {
        List<PayableRow> rows = new ArrayList<>();
        for (LedgerService.PayableAccount account : ledgerService.payableAccounts()) {
            rows.add(toPayableRow(account));
        }
        return rows;
    }

    /**
     * 待打款分页：关键字与分页都在库里过滤，页面只拿一页。
     *
     * @param keyword  商户名或账户号，可空
     * @param pageNum  页码，从 1 开始
     * @param pageSize 每页条数，1~200
     * @return 分页结果
     */
    public PageResult<PayableRow> payablePage(String keyword, int pageNum, int pageSize) {
        LedgerService.PayablePage page = ledgerService.payableAccountsPage(keyword, pageNum, pageSize);
        List<PayableRow> rows = page.rows().stream().map(this::toPayableRow).toList();
        int size = Math.max(1, pageSize);
        int pages = (int) Math.ceil((double) page.total() / size);
        return new PageResult<>(rows, page.total(), Math.max(1, pageNum), size, pages);
    }

    /** 待结算科目号形如 L-PAYABLE:商户号:币种，拆出商户与币种 */
    private PayableRow toPayableRow(LedgerService.PayableAccount account) {
        String[] parts = account.accountNo().split(":");
        String merchantNo = parts.length > 1 ? parts[1] : "";
        String currency = parts.length > 2 ? parts[2] : account.currency();
        String name = account.accountName() == null ? merchantNo
                : account.accountName().replaceFirst("商户待结算:", "");
        return new PayableRow(account.accountNo(), merchantNo, name, currency, account.payableMinor());
    }

    /**
     * 单商户待结算：按商户前缀直查，不再从全量待结算里过滤。
     *
     * @param merchantNo 商户号
     * @return 该商户的待结算行
     */
    public List<PayableRow> payablesOf(String merchantNo) {
        return ledgerService.payableAccountsOf(merchantNo).stream().map(this::toPayableRow).toList();
    }

    /**
     * 单商户已打款合计。
     *
     * @param merchantNo 商户号
     * @return 合计（分）
     */
    public long paidOutOf(String merchantNo) {
        return entries.merchantPayoutSum(merchantNo);
    }

    /**
     * 结算单：批次是渠道视角（一个渠道一天一批），商户要看的是同一批里「我这一份」。
     * 所以按 batchNo + merchantNo 再聚合一层，不建新表。
     */
    public List<StatementRow> statements() {
        List<StatementRow> rows = new ArrayList<>();
        for (Map<String, Object> r : items.statementRows()) {
            Object date = r.get("settleDate");
            LocalDate settleDate = date instanceof java.sql.Date sd ? sd.toLocalDate() : (LocalDate) date;
            rows.add(new StatementRow(String.valueOf(r.get("batchNo")), settleDate,
                    String.valueOf(r.get("channelCode")),
                    String.valueOf(r.get("merchantNo")),
                    String.valueOf(r.get("merchantName")),
                    String.valueOf(r.get("currency")),
                    ((Number) r.get("grossMinor")).longValue(),
                    ((Number) r.get("costMinor")).longValue(),
                    ((Number) r.get("netMinor")).longValue(),
                    ((Number) r.get("itemCount")).intValue()));
        }
        return rows;
    }

    /**
     * 结算单分页：分组在库内完成，只取当前页与总数。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<StatementRow> statementsPage(String keyword, int pageNum, int pageSize) {
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<Map<String, Object>> query =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        // 分组 SQL：关掉 count 列优化，由分页插件生成 COUNT(*) FROM (分组 SQL) 子查询
        query.setOptimizeCountSql(false);
        com.baomidou.mybatisplus.core.metadata.IPage<Map<String, Object>> result =
                items.statementRowsPage(query, kw);
        List<StatementRow> rows = new ArrayList<>();
        for (Map<String, Object> r : result.getRecords()) {
            rows.add(toStatementRow(r));
        }
        long total = result.getTotal();
        int pages = (int) ((total + size - 1) / size);
        return new com.chaipay.common.base.PageResult<>(rows, total, no, size, pages);
    }

    /**
     * 打款记录分页：账本 MERCHANT_PAYOUT 借方向，库内切页。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<PayoutRow> payoutsPage(int pageNum, int pageSize) {
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<LedgerEntry> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(entries.selectPage(page,
                Wrappers.<LedgerEntry>lambdaQuery()
                        .eq(LedgerEntry::getBizType, Enums.LedgerBizType.MERCHANT_PAYOUT)
                        .eq(LedgerEntry::getDirection, Enums.Direction.DEBIT)
                        .orderByDesc(LedgerEntry::getId)), e -> {
            String[] parts = e.getAccountNo().split(":");
            String merchantNo = parts.length > 1 ? parts[1] : "";
            return new PayoutRow(e.getRefNo(), merchantNo, e.getCurrency(), e.getAmountMinor(), e.getCreatedAt());
        });
    }

    /** 结算单行转换：SQL 的 Map 到强类型，日期兼容 java.sql.Date。 */
    private StatementRow toStatementRow(Map<String, Object> r) {
        Object date = r.get("settleDate");
        LocalDate settleDate = date instanceof java.sql.Date sd ? sd.toLocalDate() : (LocalDate) date;
        return new StatementRow(String.valueOf(r.get("batchNo")), settleDate,
                String.valueOf(r.get("channelCode")),
                String.valueOf(r.get("merchantNo")),
                String.valueOf(r.get("merchantName")),
                String.valueOf(r.get("currency")),
                ((Number) r.get("grossMinor")).longValue(),
                ((Number) r.get("costMinor")).longValue(),
                ((Number) r.get("netMinor")).longValue(),
                ((Number) r.get("itemCount")).intValue());
    }

    /** 打款记录。账本里只有 MERCHANT_PAYOUT 分录，没有单独的打款表，页面口径以此为准 */
    public List<PayoutRow> payouts() {
        return entries.selectList(Wrappers.<LedgerEntry>lambdaQuery()
                        .eq(LedgerEntry::getBizType, Enums.LedgerBizType.MERCHANT_PAYOUT)
                        .eq(LedgerEntry::getDirection, Enums.Direction.DEBIT)
                        .orderByDesc(LedgerEntry::getId)
                        .last("LIMIT 200"))
                .stream()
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
