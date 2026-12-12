package com.chaipay.platform.trace;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.fx.entity.Declaration;
import com.chaipay.fx.entity.FxDeal;
import com.chaipay.fx.entity.FxQuote;
import com.chaipay.fx.repository.DeclarationRepository;
import com.chaipay.fx.repository.FxDealRepository;
import com.chaipay.fx.repository.FxQuoteRepository;
import com.chaipay.open.gateway.ChaipaySign;
import com.chaipay.outbox.OutboxEvent;
import com.chaipay.outbox.OutboxRepository;
import com.chaipay.payment.entity.PaymentAttempt;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.repository.PaymentAttemptRepository;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.settlement.entity.PayoutItem;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.entity.SettlementItem;
import com.chaipay.settlement.entity.SettlementPayout;
import com.chaipay.settlement.repository.PayoutItemRepository;
import com.chaipay.settlement.repository.SettlementBatchRepository;
import com.chaipay.settlement.repository.SettlementItemRepository;
import com.chaipay.settlement.repository.SettlementPayoutRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 跨境交易全链路聚合：把散在多张表里的分段状态按一笔单拼成时间轴。
 *
 * <p>只读聚合，不改任何状态。某一段没发生（没成交、没申报、还没清算）就不出节点，
 * 前端据此判断「卡在哪一段」，不需要再回头翻七八张表。
 */
@Service
public class CrossBorderTraceService {

    /** 出款明细按「逐笔交易」落账，来源单号就是支付单号，与出款服务写入时保持一致 */
    private static final String SOURCE_TRADE = PayoutItem.TRADE;

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final PaymentIntentRepository intents;
    private final PaymentAttemptRepository attempts;
    private final FxQuoteRepository quotes;
    private final FxDealRepository deals;
    private final DeclarationRepository declarations;
    private final OutboxRepository outbox;
    private final SettlementItemRepository items;
    private final SettlementBatchRepository batches;
    private final SettlementPayoutRepository payouts;
    private final PayoutItemRepository payoutItems;

    public CrossBorderTraceService(PaymentIntentRepository intents,
                                   PaymentAttemptRepository attempts,
                                   FxQuoteRepository quotes,
                                   FxDealRepository deals,
                                   DeclarationRepository declarations,
                                   OutboxRepository outbox,
                                   SettlementItemRepository items,
                                   SettlementBatchRepository batches,
                                   SettlementPayoutRepository payouts,
                                   PayoutItemRepository payoutItems) {
        this.intents = intents;
        this.attempts = attempts;
        this.quotes = quotes;
        this.deals = deals;
        this.declarations = declarations;
        this.outbox = outbox;
        this.items = items;
        this.batches = batches;
        this.payouts = payouts;
        this.payoutItems = payoutItems;
    }

    /**
     * 按支付单号聚合全链路。
     *
     * @param intentNo 支付单号
     * @return 主单 + 节点时间轴
     */
    public CrossBorderTraceVO trace(String intentNo) {
        PaymentIntent intent = intents.findByIntentNo(intentNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "支付单不存在：" + intentNo));
        List<PaymentAttempt> tryList = attempts.findByIntentNoOrderByIdAsc(intentNo);

        List<CrossBorderTraceVO.Node> nodes = new ArrayList<>();
        nodes.add(createNode(intent));
        riskNode(intent).ifPresent(nodes::add);
        fxNode(intent).ifPresent(nodes::add);
        dealNode(intent).ifPresent(nodes::add);
        for (PaymentAttempt attempt : tryList) {
            nodes.add(attemptNode(attempt));
        }
        captureNode(intent).ifPresent(nodes::add);
        declarationNode(intentNo).ifPresent(nodes::add);

        String batchNo = resolveBatchNo(intentNo, tryList);
        if (batchNo != null) {
            batchNode(batchNo).ifPresent(nodes::add);
        }
        payoutNode(intentNo).ifPresent(nodes::add);
        notifyNode(intentNo).ifPresent(nodes::add);
        return new CrossBorderTraceVO(intent, nodes);
    }

    // ---------------------------------------------------------------- 各段

    private CrossBorderTraceVO.Node createNode(PaymentIntent intent) {
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("intentNo", intent.getIntentNo());
        extra.put("orderNo", intent.getOrderNo());
        extra.put("merchantNo", intent.getMerchantNo());
        extra.put("country", intent.getCountry() == null ? "" : intent.getCountry());
        extra.put("paymentMethod", intent.getPaymentMethod() == null ? "" : intent.getPaymentMethod());
        extra.put("cardBin", intent.getCardBin() == null ? "" : intent.getCardBin());

        String detail = "商户 " + intent.getMerchantName() + "（" + intent.getMerchantNo() + "）受理订单 "
                + intent.getOrderNo() + "，发生地 " + (intent.getCountry() == null ? "未填" : intent.getCountry())
                + "，支付方式 " + (intent.getPaymentMethod() == null ? "CARD" : intent.getPaymentMethod());
        return new CrossBorderTraceVO.Node("CREATE", "下单受理", intent.getStatus().name(),
                fmt(intent.getCreatedAt()), detail, intent.getAmountMinor(), intent.getCurrency(), extra);
    }

    private Optional<CrossBorderTraceVO.Node> riskNode(PaymentIntent intent) {
        if (intent.getRiskDecision() == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("decision", intent.getRiskDecision().name());
        String detail = intent.getRiskReason() == null || intent.getRiskReason().isBlank()
                ? "风控未命中规则" : intent.getRiskReason();
        return Optional.of(new CrossBorderTraceVO.Node("RISK", "风控决策", intent.getRiskDecision().name(),
                fmt(intent.getCreatedAt()), detail, null, null, extra));
    }

    private Optional<CrossBorderTraceVO.Node> fxNode(PaymentIntent intent) {
        if (intent.getFxQuoteNo() == null && intent.getFxRate() == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        String status = "LOCKED";
        String detail;
        FxQuote quote = intent.getFxQuoteNo() == null ? null
                : quotes.findByQuoteNo(intent.getFxQuoteNo()).orElse(null);
        if (quote != null) {
            status = quote.getStatus().name();
            extra.put("quoteNo", quote.getQuoteNo());
            extra.put("midRate", plain(quote.getMidRate()));
            extra.put("clientRate", plain(quote.getClientRate()));
            extra.put("spreadBps", String.valueOf(quote.getSpreadBps()));
            extra.put("expiresAt", fmt(quote.getExpiresAt()));
            detail = quote.getBaseCurrency() + "→" + quote.getQuoteCurrency()
                    + " 中间价 " + plain(quote.getMidRate()) + "，客户价 " + plain(quote.getClientRate())
                    + "，点差 " + quote.getSpreadBps() + "bp";
        } else {
            detail = "已锁汇，汇率 " + plain(intent.getFxRate());
        }
        if (intent.getFxQuoteNo() != null) {
            extra.put("quoteNo", intent.getFxQuoteNo());
        }
        if (intent.getFxRate() != null) {
            extra.put("lockedRate", plain(intent.getFxRate()));
        }
        return Optional.of(new CrossBorderTraceVO.Node("FX", "锁汇", status,
                fmt(intent.getCreatedAt()), detail, null, null, extra));
    }

    /**
     * 换汇成交与交割：锁汇只是锁住价格，成交才真正换掉币种，交割才动账。
     * 这一段没出现，说明商户用的是通道自动换汇，没有走平台的换汇台。
     */
    private Optional<CrossBorderTraceVO.Node> dealNode(PaymentIntent intent) {
        if (intent.getFxQuoteNo() == null) {
            return Optional.empty();
        }
        FxDeal deal = deals.findByQuoteNo(intent.getFxQuoteNo()).orElse(null);
        if (deal == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("dealNo", deal.getDealNo());
        extra.put("dealType", deal.getDealType().name());
        extra.put("base", deal.getBaseCurrency());
        extra.put("quote", deal.getQuoteCurrency());
        extra.put("rate", plain(deal.getRate()));
        extra.put("converted", plain(java.math.BigDecimal.valueOf(deal.getConvertedMinor())));
        extra.put("valueDate", deal.getValueDate() == null ? "" : deal.getValueDate().toString());
        if (deal.getVoucherNo() != null) {
            extra.put("voucherNo", deal.getVoucherNo());
        }
        if (deal.getBankRef() != null) {
            extra.put("bankRef", deal.getBankRef());
        }

        String detail = "成交 " + deal.getDealNo() + "（" + deal.getDealType().name() + "），"
                + deal.getBaseCurrency() + "→" + deal.getQuoteCurrency()
                + "，汇率 " + plain(deal.getRate())
                + "，起息日 " + (deal.getValueDate() == null ? "未定" : deal.getValueDate())
                + (deal.getStatus() == Enums.FxDealStatus.SUCCESS
                    ? "，已交割，记账批次 " + deal.getVoucherNo()
                    : "，待交割");
        return Optional.of(new CrossBorderTraceVO.Node("FX_DEAL", "换汇交割", deal.getStatus().name(),
                fmt(deal.getCreatedAt()), detail, deal.getAmountMinor(), deal.getBaseCurrency(), extra));
    }

    private CrossBorderTraceVO.Node attemptNode(PaymentAttempt attempt) {
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("attemptNo", attempt.getAttemptNo());
        extra.put("channelCode", attempt.getChannelCode());
        extra.put("channelName", attempt.getChannelName());
        if (attempt.getChannelRef() != null) {
            extra.put("channelRef", attempt.getChannelRef());
        }
        if (attempt.getDeclineCode() != null) {
            extra.put("declineCode", attempt.getDeclineCode());
        }
        extra.put("latencyMs", String.valueOf(attempt.getLatencyMs()));
        if (attempt.getRouteReason() != null) {
            extra.put("routeReason", attempt.getRouteReason());
        }

        StringBuilder detail = new StringBuilder("通道 ").append(attempt.getChannelName())
                .append("（").append(attempt.getChannelCode()).append("）")
                .append(attempt.getMessage() == null ? "" : "：" + attempt.getMessage())
                .append("，耗时 ").append(attempt.getLatencyMs()).append("ms");
        if (attempt.getRouteReason() != null && !attempt.getRouteReason().isBlank()) {
            detail.append("，路由理由：").append(attempt.getRouteReason());
        }
        return new CrossBorderTraceVO.Node("CHANNEL", "通道授权", attempt.getStatus().name(),
                fmt(attempt.getFinishedAt() == null ? attempt.getCreatedAt() : attempt.getFinishedAt()),
                detail.toString(), attempt.getAmountMinor(), attempt.getCurrency(), extra);
    }

    private Optional<CrossBorderTraceVO.Node> captureNode(PaymentIntent intent) {
        if (intent.getCapturedAt() == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("settleCurrency", intent.getSettleCurrency());
        extra.put("settleAmount", ChaipaySign.toMajor(intent.getSettleAmountMinor(), intent.getSettleCurrency()));
        extra.put("fee", ChaipaySign.toMajor(intent.getFeeMinor(), intent.getSettleCurrency()));
        extra.put("channelCost", ChaipaySign.toMajor(intent.getChannelCostMinor(), intent.getSettleCurrency()));
        extra.put("platformFee", ChaipaySign.toMajor(intent.getPlatformFeeMinor(), intent.getSettleCurrency()));

        String detail = "请款成功，结算币种 " + intent.getSettleCurrency() + "，结算金额 "
                + ChaipaySign.toMajor(intent.getSettleAmountMinor(), intent.getSettleCurrency())
                + "，商户手续费 " + ChaipaySign.toMajor(intent.getFeeMinor(), intent.getSettleCurrency())
                + "，通道成本 " + ChaipaySign.toMajor(intent.getChannelCostMinor(), intent.getSettleCurrency())
                + "，平台净收入 " + ChaipaySign.toMajor(intent.getPlatformFeeMinor(), intent.getSettleCurrency());
        return Optional.of(new CrossBorderTraceVO.Node("CAPTURE", "请款入账", "CAPTURED",
                fmt(intent.getCapturedAt()), detail, intent.getSettleAmountMinor(),
                intent.getSettleCurrency(), extra));
    }

    /**
     * 涉外收付申报：跨境收款在请款成功时生成，走到这里说明合规动作已经落库。
     */
    private Optional<CrossBorderTraceVO.Node> declarationNode(String intentNo) {
        Declaration d = declarations.findByBizTypeAndRefNo(Enums.DeclarationBizType.COLLECTION, intentNo)
                .orElse(null);
        if (d == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("declarationNo", d.getDeclarationNo());
        extra.put("tradeCode", d.getTradeCode());
        extra.put("usdAmount", ChaipaySign.toMajor(d.getAmountUsdMinor(), "USD"));
        extra.put("declareType", d.getDeclareType());
        if (d.getBankRef() != null) {
            extra.put("bankRef", d.getBankRef());
        }
        String detail = "申报单 " + d.getDeclarationNo() + "，国际收支交易编码 " + d.getTradeCode()
                + "，折美元 " + ChaipaySign.toMajor(d.getAmountUsdMinor(), "USD")
                + "，申报方式 " + d.getDeclareType()
                + (d.getStatus() == Enums.DeclarationStatus.ACCEPTED ? "，银行已受理"
                    : d.getStatus() == Enums.DeclarationStatus.SUBMITTED ? "，已报送待受理" : "，待报送");
        return Optional.of(new CrossBorderTraceVO.Node("DECLARATION", "涉外申报", d.getStatus().name(),
                fmt(d.getSubmittedAt() == null ? d.getCreatedAt() : d.getSubmittedAt()),
                detail, d.getAmountMinor(), d.getCurrency(), extra));
    }

    private Optional<CrossBorderTraceVO.Node> batchNode(String batchNo) {
        SettlementBatch batch = batches.findByBatchNo(batchNo).orElse(null);
        if (batch == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("batchNo", batch.getBatchNo());
        extra.put("channelCode", batch.getChannelCode());
        extra.put("settleDate", batch.getSettleDate() == null ? "" : batch.getSettleDate().toString());
        extra.put("itemCount", String.valueOf(batch.getItemCount()));
        extra.put("gross", ChaipaySign.toMajor(batch.getGrossMinor(), batch.getCurrency()));
        extra.put("net", ChaipaySign.toMajor(batch.getNetMinor(), batch.getCurrency()));

        String detail = "进入清算批次 " + batch.getBatchNo() + "（" + batch.getChannelName()
                + "，" + batch.getSettleDate() + "），本批 " + batch.getItemCount() + " 笔，净额 "
                + ChaipaySign.toMajor(batch.getNetMinor(), batch.getCurrency()) + " " + batch.getCurrency();
        return Optional.of(new CrossBorderTraceVO.Node("SETTLEMENT", "清算入批", batch.getStatus().name(),
                fmt(batch.getCreatedAt()), detail, batch.getNetMinor(), batch.getCurrency(), extra));
    }

    private Optional<CrossBorderTraceVO.Node> payoutNode(String intentNo) {
        List<PayoutItem> covered = payoutItems
                .findBySourceTypeAndSourceNoOrderByIdAsc(SOURCE_TRADE, intentNo);
        if (covered.isEmpty()) {
            return Optional.empty();
        }
        PayoutItem item = covered.get(0);
        SettlementPayout payout = payouts.findByPayoutNo(item.getPayoutNo()).orElse(null);
        if (payout == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("payoutNo", payout.getPayoutNo());
        extra.put("merchantNo", payout.getMerchantNo());
        extra.put("settleAccountNo", payout.getSettleAccountNo() == null ? "" : payout.getSettleAccountNo());
        extra.put("net", ChaipaySign.toMajor(payout.getNetMinor(), payout.getCurrency()));
        if (payout.getBankReceiptNo() != null) {
            extra.put("bankReceiptNo", payout.getBankReceiptNo());
        }
        if (payout.getFailReason() != null) {
            extra.put("failReason", payout.getFailReason());
        }

        String detail = "打款单 " + payout.getPayoutNo() + "，覆盖 " + payout.getItemCount()
                + " 笔结算单，净额 " + ChaipaySign.toMajor(payout.getNetMinor(), payout.getCurrency())
                + " " + payout.getCurrency()
                + (payout.getBankReceiptNo() == null ? "" : "，银行回执 " + payout.getBankReceiptNo());
        return Optional.of(new CrossBorderTraceVO.Node("PAYOUT", "结算出款", payout.getStatus().name(),
                fmt(payout.getCompletedAt() == null ? payout.getSubmittedAt() : payout.getCompletedAt()),
                detail, payout.getNetMinor(), payout.getCurrency(), extra));
    }

    /**
     * 商户回调：外盒事件是否已真正送到商户 webhook，看状态与重试次数就知道卡在哪。
     */
    private Optional<CrossBorderTraceVO.Node> notifyNode(String intentNo) {
        List<OutboxEvent> events = outbox.findByRefNoOrderByIdDesc(intentNo);
        if (events.isEmpty()) {
            return Optional.empty();
        }
        OutboxEvent event = events.get(0);
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("eventId", event.getEventId());
        extra.put("eventType", event.getEventType());
        extra.put("retryCount", String.valueOf(event.getRetryCount()));
        String detail = "事件 " + event.getEventType() + " 当前 " + event.getStatus().name()
                + "，重试 " + event.getRetryCount() + " 次"
                + (event.getSentAt() == null ? "，尚未送达" : "，送达时间 " + fmt(event.getSentAt()));
        return Optional.of(new CrossBorderTraceVO.Node("NOTIFY", "商户通知", event.getStatus().name(),
                fmt(event.getSentAt() == null ? event.getCreatedAt() : event.getSentAt()),
                detail, null, null, extra));
    }

    // ---------------------------------------------------------------- 辅助

    /**
     * 批次号优先从通道尝试上取（打款核销时写回），取不到再按支付单反查结算明细。
     */
    private String resolveBatchNo(String intentNo, List<PaymentAttempt> tryList) {
        for (int i = tryList.size() - 1; i >= 0; i--) {
            String batchNo = tryList.get(i).getSettlementBatchNo();
            if (batchNo != null && !batchNo.isBlank()) {
                return batchNo;
            }
        }
        SettlementItem item = items.findByIntentNo(intentNo).orElse(null);
        return item == null ? null : item.getBatchNo();
    }

    private static String fmt(LocalDateTime time) {
        return time == null ? null : time.format(TS);
    }

    private static String plain(java.math.BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }
}