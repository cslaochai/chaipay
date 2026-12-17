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

import java.time.Duration;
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
 *
 * <p>每个节点的时间取该段自己落库的时刻，不用建单时间凑：风控看 risk_at、
 * 锁汇看报价单、授权看尝试的完成时间、请款看 captured_at、申报看报送时间，
 * 清算/出款看批次与打款单。这样时间轴上的间隔就是业务真实等待，而不是同一秒。
 */
@Service
public class CrossBorderTraceService {

    /** 出款明细按「逐笔交易」落账，来源单号就是支付单号，与出款服务写入时保持一致 */
    private static final String SOURCE_TRADE = PayoutItem.TRADE;

    /** 时间轴只到秒：业务看的是「哪一分哪一秒走到哪一段」，毫秒对运营没有决策价值 */
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 换汇成交类型的中文口径，与前端字典一致，避免句子中间夹英文枚举 */
    private static final Map<String, String> DEAL_TYPE = Map.of(
            "SETTLE", "结汇", "SALE", "售汇", "BUY", "平台买入", "SELL", "平台卖出");

    /** 申报方式 */
    private static final Map<String, String> DECLARE_TYPE = Map.of(
            "AGENT", "平台代申报", "SELF", "商户自行申报");

    /** 商户回调事件状态 */
    private static final Map<String, String> OUTBOX_STATUS = Map.of(
            "PENDING", "待投递", "SENT", "已送达", "FAILED", "投递失败");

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

        List<Stage> stages = new ArrayList<>();
        stages.add(createStage(intent));
        riskStage(intent).ifPresent(stages::add);
        fxStage(intent).ifPresent(stages::add);
        dealStage(intent).ifPresent(stages::add);
        for (PaymentAttempt attempt : tryList) {
            stages.add(attemptStage(attempt));
        }
        captureStage(intent).ifPresent(stages::add);
        declarationStage(intentNo).ifPresent(stages::add);

        String batchNo = resolveBatchNo(intentNo, tryList);
        if (batchNo != null) {
            batchStage(batchNo).ifPresent(stages::add);
        }
        payoutStage(intentNo).ifPresent(stages::add);
        notifyStage(intent).ifPresent(stages::add);
        return new CrossBorderTraceVO(intent, toNodes(stages));
    }

    /**
     * 把带真实时刻的段落转成对外的节点，顺手算出「距上一段多久」。
     */
    private List<CrossBorderTraceVO.Node> toNodes(List<Stage> stages) {
        List<CrossBorderTraceVO.Node> nodes = new ArrayList<>(stages.size());
        LocalDateTime prev = null;
        for (Stage s : stages) {
            long elapsed = 0;
            if (prev != null && s.at() != null && !s.at().isBefore(prev)) {
                elapsed = Duration.between(prev, s.at()).toMillis();
            }
            nodes.add(new CrossBorderTraceVO.Node(s.code(), s.title(), s.status(), fmt(s.at()),
                    s.detail(), s.amountMinor(), s.currency(), s.extra(), elapsed));
            if (s.at() != null) {
                prev = prev == null || s.at().isAfter(prev) ? s.at() : prev;
            }
        }
        return nodes;
    }

    // ---------------------------------------------------------------- 各段

    private Stage createStage(PaymentIntent intent) {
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
        return new Stage("CREATE", "下单受理", intent.getStatus().name(), intent.getCreatedAt(), detail,
                intent.getAmountMinor(), intent.getCurrency(), extra);
    }

    private Optional<Stage> riskStage(PaymentIntent intent) {
        if (intent.getRiskDecision() == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("decision", intent.getRiskDecision().name());
        String detail = intent.getRiskReason() == null || intent.getRiskReason().isBlank()
                ? "风控未命中规则" : intent.getRiskReason();
        // 老单没有 risk_at：退回建单时间，宁可显示成同秒也不编一个假时点
        LocalDateTime at = intent.getRiskAt() == null ? intent.getCreatedAt() : intent.getRiskAt();
        return Optional.of(new Stage("RISK", "风控决策", intent.getRiskDecision().name(), at, detail,
                null, null, extra));
    }

    private Optional<Stage> fxStage(PaymentIntent intent) {
        if (intent.getFxQuoteNo() == null && intent.getFxRate() == null) {
            return Optional.empty();
        }
        Map<String, String> extra = new LinkedHashMap<>();
        String status = "LOCKED";
        String detail;
        LocalDateTime at = intent.getCreatedAt();
        FxQuote quote = intent.getFxQuoteNo() == null ? null
                : quotes.findByQuoteNo(intent.getFxQuoteNo()).orElse(null);
        if (quote != null) {
            status = quote.getStatus().name();
            at = quote.getCreatedAt();
            extra.put("quoteNo", quote.getQuoteNo());
            extra.put("midRate", plain(quote.getMidRate()));
            extra.put("clientRate", plain(quote.getClientRate()));
            extra.put("spreadBps", String.valueOf(quote.getSpreadBps()));
            extra.put("expiresAt", fmt(quote.getExpiresAt()));
            detail = quote.getBaseCurrency() + "→" + quote.getQuoteCurrency()
                    + " 中间价 " + plain(quote.getMidRate()) + "，客户价 " + plain(quote.getClientRate())
                    + "，点差 " + quote.getSpreadBps() + " 个基点";
        } else {
            detail = "已锁汇，汇率 " + plain(intent.getFxRate());
            extra.put("quoteNo", intent.getFxQuoteNo());
        }
        if (intent.getFxRate() != null) {
            extra.put("lockedRate", plain(intent.getFxRate()));
        }
        return Optional.of(new Stage("FX", "锁汇", status, at, detail, null, null, extra));
    }

    /**
     * 换汇成交与交割：锁汇只是锁住价格，成交才真正换掉币种，交割才动账。
     * 这一段没出现，说明商户用的是通道自动换汇，没有走平台的换汇台。
     */
    private Optional<Stage> dealStage(PaymentIntent intent) {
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
        extra.put("converted", ChaipaySign.toMajor(deal.getConvertedMinor(), deal.getQuoteCurrency()));
        extra.put("valueDate", deal.getValueDate() == null ? "" : deal.getValueDate().toString());
        if (deal.getVoucherNo() != null) {
            extra.put("voucherNo", deal.getVoucherNo());
        }
        if (deal.getBankRef() != null) {
            extra.put("bankRef", deal.getBankRef());
        }

        String detail = "成交 " + deal.getDealNo() + "（" + label(DEAL_TYPE, deal.getDealType().name()) + "），"
                + deal.getBaseCurrency() + "→" + deal.getQuoteCurrency()
                + "，汇率 " + plain(deal.getRate())
                + "，起息日 " + (deal.getValueDate() == null ? "未定" : deal.getValueDate())
                + (deal.getStatus() == Enums.FxDealStatus.SUCCESS
                    ? "，已交割，记账批次 " + deal.getVoucherNo()
                    : "，待交割");
        return Optional.of(new Stage("FX_DEAL", "换汇交割", deal.getStatus().name(), deal.getCreatedAt(),
                detail, deal.getAmountMinor(), deal.getBaseCurrency(), extra));
    }

    private Stage attemptStage(PaymentAttempt attempt) {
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
        if (attempt.getRouteReason() != null) {
            extra.put("routeReason", attempt.getRouteReason());
        }

        StringBuilder detail = new StringBuilder("通道 ").append(attempt.getChannelName())
                .append("（").append(attempt.getChannelCode()).append("）")
                .append(attempt.getMessage() == null ? "" : "：" + attempt.getMessage());
        if (attempt.getRouteReason() != null && !attempt.getRouteReason().isBlank()) {
            detail.append("，路由理由：").append(attempt.getRouteReason());
        }
        // 授权段的时间取渠道返回的时刻；还没返回（待付款/待 3DS）就退回发起时刻
        LocalDateTime at = attempt.getFinishedAt() == null ? attempt.getCreatedAt() : attempt.getFinishedAt();
        return new Stage("CHANNEL", "通道授权", attempt.getStatus().name(), at, detail.toString(),
                attempt.getAmountMinor(), attempt.getCurrency(), extra);
    }

    private Optional<Stage> captureStage(PaymentIntent intent) {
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
        return Optional.of(new Stage("CAPTURE", "请款入账", "CAPTURED", intent.getCapturedAt(), detail,
                intent.getSettleAmountMinor(), intent.getSettleCurrency(), extra));
    }

    /**
     * 涉外收付申报：跨境收款在请款成功时生成，走到这里说明合规动作已经落库。
     */
    private Optional<Stage> declarationStage(String intentNo) {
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
                + "，申报方式 " + label(DECLARE_TYPE, d.getDeclareType())
                + (d.getStatus() == Enums.DeclarationStatus.ACCEPTED ? "，银行已受理"
                    : d.getStatus() == Enums.DeclarationStatus.SUBMITTED ? "，已报送待受理" : "，待报送");
        // 同上：待报送的申报单还没有报送时刻，就留空，别用落单时间顶上去
        LocalDateTime at = d.getSubmittedAt();
        return Optional.of(new Stage("DECLARATION", "涉外申报", d.getStatus().name(), at, detail,
                d.getAmountMinor(), d.getCurrency(), extra));
    }

    private Optional<Stage> batchStage(String batchNo) {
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
        return Optional.of(new Stage("SETTLEMENT", "清算入批", batch.getStatus().name(), batch.getCreatedAt(),
                detail, batch.getNetMinor(), batch.getCurrency(), extra));
    }

    private Optional<Stage> payoutStage(String intentNo) {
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
        LocalDateTime at = payout.getCompletedAt() != null ? payout.getCompletedAt()
                : payout.getSubmittedAt() != null ? payout.getSubmittedAt() : payout.getCreatedAt();
        return Optional.of(new Stage("PAYOUT", "结算出款", payout.getStatus().name(), at, detail,
                payout.getNetMinor(), payout.getCurrency(), extra));
    }

    /**
     * 商户通知：按「收款到账」的口径告诉商户收了多少、是哪个商户订单（类似支付宝的到账提示），
     * 再带上回调投递状态与重试次数，一眼能看出这笔通知有没有送到商户。
     */
    private Optional<Stage> notifyStage(PaymentIntent intent) {
        List<OutboxEvent> events = outbox.findByRefNoOrderByIdDesc(intent.getIntentNo());
        if (events.isEmpty()) {
            return Optional.empty();
        }
        OutboxEvent event = events.get(0);
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("eventId", event.getEventId());
        extra.put("eventType", event.getEventType());
        extra.put("retryCount", String.valueOf(event.getRetryCount()));

        String amount = ChaipaySign.toMajor(intent.getAmountMinor(), intent.getCurrency())
                + " " + intent.getCurrency();
        String headline = switch (event.getEventType()) {
            case "payment.captured" -> "收款到账 " + amount;
            case "payment.failed" -> "支付失败 " + amount;
            case "payment.canceled" -> "支付撤销 " + amount;
            case "refund.succeeded" -> "退款 " + amount;
            default -> "交易金额 " + amount;
        };
        String detail = headline + "（商户订单号 " + intent.getOrderNo() + "），通知"
                + label(OUTBOX_STATUS, event.getStatus().name())
                + "，重试 " + event.getRetryCount() + " 次"
                + (event.getSentAt() == null ? "" : "，送达时间 " + fmt(event.getSentAt()));
        // 时间只认真正送达的时刻：还没送出去就是「没有时刻」，不能拿建事件的时间冒充
        LocalDateTime at = event.getSentAt();
        return Optional.of(new Stage("NOTIFY", "商户通知", event.getStatus().name(), at, detail,
                intent.getAmountMinor(), intent.getCurrency(), extra));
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

    /** 枚举码转中文，未收录回显原码，不编造译名。 */
    private static String label(Map<String, String> dict, String code) {
        if (code == null || code.isBlank()) {
            return "未填";
        }
        return dict.getOrDefault(code, code);
    }

    private static String fmt(LocalDateTime time) {
        return time == null ? null : time.format(TS);
    }

    private static String plain(java.math.BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    /**
     * 内部用的一个段落：比对外节点多带一个真实时刻，节点上的间隔由它算出来。
     */
    private record Stage(String code, String title, String status, LocalDateTime at, String detail,
                         Long amountMinor, String currency, Map<String, String> extra) {
    }
}
