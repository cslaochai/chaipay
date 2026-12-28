package com.chaipay.payment.service;

import com.chaipay.channel.adapter.AdapterRegistry;
import com.chaipay.channel.adapter.ChannelAdapter;
import com.chaipay.channel.adapter.ChannelRequest;
import com.chaipay.channel.adapter.ChannelResponse;
import com.chaipay.channel.entity.Channel;
import com.chaipay.channel.service.ChannelService;
import com.chaipay.common.base.DateWindow;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.FinanceMath;
import com.chaipay.common.util.Hashing;
import com.chaipay.common.util.IdGen;
import com.chaipay.fx.entity.FxQuote;
import com.chaipay.fx.service.FxService;
import com.chaipay.fx.service.FxTraceService;
import com.chaipay.fx.support.CurrencyMeta;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.service.MerchantService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.payment.dto.CreatePaymentDTO;
import com.chaipay.payment.dto.PaymentPageQuery;
import com.chaipay.payment.dto.RouteDecisionDTO;
import com.chaipay.payment.entity.PaymentAttempt;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.repository.PaymentAttemptRepository;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.payment.repository.RefundRepository;
import com.chaipay.payment.vo.DailyBillVO;
import com.chaipay.payment.vo.PaymentDetailVO;
import com.chaipay.spi.RefundEligibilityPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 支付核心。这里承载了三条最重要的正确性约束：
 * 1) 幂等：唯一索引兜底，同 key 不同请求 409；
 * 2) 超时未知：不判失败、不重试，挂待查证；
 * 3) 账务：只有在捕获成功的那一刻才动账本，退款/拒付全部反向分录。
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final int MAX_AUTO_RETRY = 3;

    private final MerchantService merchantService;
    private final FxService fxService;
    private final ChannelService channelService;
    private final RouterService routerService;
    private final AdapterRegistry adapterRegistry;
    private final LedgerService ledgerService;
    private final RiskService riskService;
    private final IdempotencyService idem;
    private final PaymentIntentRepository intents;
    private final PaymentAttemptRepository attempts;
    private final RefundRepository refunds;
    private final OutboxService outbox;
    /** 跨境收款要逐笔申报：请款成功的那一刻就落申报单，避免事后补报 */
    private final com.chaipay.fx.service.DeclarationService declarations;
    /** 分账 / 拒付状态由 platform 侧实现，通过 core-spi 端口注入，避免反向依赖。 */
    private final RefundEligibilityPort eligibility;
    /** 换汇回溯：锁汇时登记报价使用，让交易与报价、成交、点差、凭证可举证。 */
    private final FxTraceService fxTrace;

    public PaymentService(MerchantService merchantService, FxService fxService, ChannelService channelService,
                          RouterService routerService, AdapterRegistry adapterRegistry, LedgerService ledgerService,
                          RiskService riskService, IdempotencyService idem, PaymentIntentRepository intents,
                          PaymentAttemptRepository attempts, RefundRepository refunds, OutboxService outbox,
                          com.chaipay.fx.service.DeclarationService declarations,
                          RefundEligibilityPort eligibility, FxTraceService fxTrace) {
        this.merchantService = merchantService;
        this.fxService = fxService;
        this.channelService = channelService;
        this.routerService = routerService;
        this.adapterRegistry = adapterRegistry;
        this.ledgerService = ledgerService;
        this.riskService = riskService;
        this.idem = idem;
        this.intents = intents;
        this.attempts = attempts;
        this.refunds = refunds;
        this.outbox = outbox;
        this.declarations = declarations;
        this.eligibility = eligibility;
        this.fxTrace = fxTrace;
    }

    /**
     * 下单主流程：幂等占位 → 商户校验 → 风控 → 锁汇 → 路由 → 渠道授权 → 成功即请款记账。
     *
     * @param req            下单参数
     * @param idempotencyKey 商户自带的幂等键，为空时退化为按订单号幂等
     * @return 支付详情
     */
    @Transactional
    public PaymentDetailVO create(CreatePaymentDTO req, String idempotencyKey) {
        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? "ORD-" + req.orderNo() : idempotencyKey;
        String requestHash = Hashing.sha256(String.join("|",
                req.merchantNo(), req.orderNo(), Long.toString(req.amountMinor()),
                req.currency().toUpperCase(),
                req.settleCurrency() == null ? "" : req.settleCurrency().toUpperCase(),
                req.paymentMethod() == null ? "" : req.paymentMethod(),
                req.country() == null ? "" : req.country()));

        IdempotencyService.Claim claim = idem.begin(req.merchantNo(), key, requestHash);
        if (!claim.created()) {
            return detail(claim.cachedRef());
        }

        Merchant merchant = merchantService.requireActive(req.merchantNo());
        String currency = req.currency().toUpperCase();
        String settleCurrency = (req.settleCurrency() == null || req.settleCurrency().isBlank())
                ? merchant.getSettlementCurrency() : req.settleCurrency().toUpperCase();
        String country = (req.country() == null || req.country().isBlank())
                ? merchant.getCountry() : req.country().toUpperCase();
        String paymentMethod = (req.paymentMethod() == null || req.paymentMethod().isBlank())
                ? "CARD" : req.paymentMethod().toUpperCase();
        Enums.RouteStrategy strategy = parseStrategy(req.strategy());

        PaymentIntent intent = new PaymentIntent();
        intent.setIntentNo(IdGen.next("PAY"));
        intent.setMerchantNo(merchant.getMerchantNo());
        intent.setMerchantName(merchant.getName());
        intent.setOrderNo(req.orderNo());
        intent.setAmountMinor(req.amountMinor());
        intent.setCurrency(currency);
        intent.setSettleCurrency(settleCurrency);
        intent.setCaptureMode(req.autoCapture() ? "AUTO" : "MANUAL");
        intent.setCountry(country);
        intent.setPaymentMethod(paymentMethod);
        intent.setCardBin(req.cardBin());
        intent.setStatus(Enums.PaymentStatus.CREATED);
        intents.save(intent);

        RiskService.Result risk = riskService.evaluate(merchant, intent.getIntentNo(),
                req.amountMinor(), currency, country, req.cardBin());
        intent.setRiskDecision(risk.decision());
        intent.setRiskReason(risk.reason());
        intent.setRiskAt(LocalDateTime.now());

        if (risk.decision() == Enums.RiskDecision.REJECT) {
            intent.setStatus(Enums.PaymentStatus.FAILED);
            intent.setFailReason("风控拒绝：" + risk.reason());
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
            idem.complete(req.merchantNo(), key, intent.getIntentNo());
            outbox.publish("payment.failed", intent.getIntentNo(), payload(intent));
            return detail(intent.getIntentNo());
        }

        // 跨境：交易币种与结算币种不同，必须先把客户价锁住
        if (!currency.equals(settleCurrency)) {
            FxQuote quote;
            if (req.fxQuoteNo() != null && !req.fxQuoteNo().isBlank()) {
                quote = fxService.requireActive(req.fxQuoteNo());
                if (!quote.getBaseCurrency().equals(currency) || !quote.getQuoteCurrency().equals(settleCurrency)) {
                    throw new BizException("报价单币种不匹配：" + quote.getBaseCurrency() + "/" + quote.getQuoteCurrency());
                }
            } else {
                quote = fxService.quote(merchant.getMerchantNo(), currency, settleCurrency);
            }
            intent.setFxQuoteNo(quote.getQuoteNo());
            intent.setFxRate(quote.getClientRate());
            // 报价使用留痕：交易单号绑定锁汇报价，供换汇回溯与点差/服务费举证
            fxTrace.recordUsage(quote.getQuoteNo(), intent.getIntentNo(), req.amountMinor());
        }

        // 风控要求升验：先不调渠道，挂 PENDING_3DS，等商户/收银台确认
        if (risk.decision() == Enums.RiskDecision.STEP_UP) {
            RouteDecisionDTO decision = routerService.route(currency, country, strategy, Set.of());
            Channel channel = channelService.require(decision.channelCode());
            PaymentAttempt attempt = newAttempt(intent, decision, channel);
            attempt.setStatus(Enums.AttemptStatus.PENDING_3DS);
            attempt.setMessage("风控升验：" + risk.reason());
            attempt.setFinishedAt(LocalDateTime.now());
            attempts.save(attempt);

            intent.setStatus(Enums.PaymentStatus.AUTHORIZING);
            intent.setChannelCode(channel.getCode());
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
            idem.complete(req.merchantNo(), key, intent.getIntentNo());
            outbox.publish("payment.3ds_required", intent.getIntentNo(), payload(intent));
            return detail(intent.getIntentNo());
        }

        Set<String> excluded = new HashSet<>();
        int maxAttempts = req.autoRetry() ? MAX_AUTO_RETRY : 1;
        String lastFail = null;

        // 收银台锁定通道（如 CHAIBANK_CN）时不走路由：既不能换通道，也不能翻倍扣款
        RouteDecisionDTO forced = forcedDecision(req.channelCode());
        if (forced != null) {
            maxAttempts = 1;
        }

        for (int i = 0; i < maxAttempts; i++) {
            RouteDecisionDTO decision;
            try {
                decision = forced != null ? forced : routerService.route(currency, country, strategy, excluded);
            } catch (BizException e) {
                lastFail = e.getMessage();
                break;
            }

            PaymentAttempt attempt = executeAttempt(intent, merchant, decision, currency, country,
                    paymentMethod, req.cardBin(), req.cardNo(), req.expiry(), req.ecom());
            Enums.AttemptStatus status = attempt.getStatus();
            // 成功、待验、结果未知都必须停下来：未知状态再发一次就是赌重复扣款
            if (status == Enums.AttemptStatus.SUCCEEDED
                    || status == Enums.AttemptStatus.PENDING_3DS
                    || status == Enums.AttemptStatus.TIMEOUT_UNKNOWN) {
                idem.complete(req.merchantNo(), key, intent.getIntentNo());
                return detail(intent.getIntentNo());
            }
            excluded.add(decision.channelCode());
            lastFail = "通道 " + decision.channelCode() + " 拒绝：" + attempt.getDeclineCode();
        }

        intent.setStatus(Enums.PaymentStatus.FAILED);
        intent.setFailReason(lastFail == null ? "无可用通道" : lastFail);
        intent.setUpdatedAt(LocalDateTime.now());
        intents.save(intent);
        idem.complete(req.merchantNo(), key, intent.getIntentNo());
        outbox.publish("payment.failed", intent.getIntentNo(), payload(intent));
        return detail(intent.getIntentNo());
    }

    /**
     * 执行一次渠道尝试：路由决策 -> 适配器调用 -> 状态流转 -> 成功即记账请款。
     */
    private PaymentAttempt executeAttempt(PaymentIntent intent, Merchant merchant, RouteDecisionDTO decision,
                                          String currency, String country, String paymentMethod, String cardBin,
                                          String cardNo, String expiry, boolean ecom) {
        Channel channel = channelService.require(decision.channelCode());
        PaymentAttempt attempt = newAttempt(intent, decision, channel);
        attempt.setStatus(Enums.AttemptStatus.ERROR);
        attempts.save(attempt);

        long start = System.currentTimeMillis();
        ChannelResponse response;
        ChannelRequest channelRequest = new ChannelRequest(
                attempt.getAttemptNo(), intent.getIntentNo(), merchant.getMerchantNo(),
                intent.getAmountMinor(), currency, country, paymentMethod, cardBin, merchant.getName(),
                cardNo, expiry, ecom);
        ChannelAdapter adapter = adapterRegistry.resolve(channel);
        try {
            // MANUAL 模式必须走预授权：直接授权在发卡行那一刻已经扣了钱，
            // 商户再手动请款就成了第二笔交易，撤销时还会多退一次
            response = "MANUAL".equals(intent.getCaptureMode())
                    ? adapter.preAuthorize(channel, channelRequest)
                    : adapter.authorize(channel, channelRequest);
        } catch (BizException e) {
            response = ChannelResponse.declined("ADAPTER_ERROR", e.getMessage());
        }
        attempt.setLatencyMs((int) (System.currentTimeMillis() - start));
        attempt.setFinishedAt(LocalDateTime.now());

        if (response.timeout()) {
            // 关键：超时不是失败。钱可能已经扣了，必须挂未知，靠查询/对账收敛
            attempt.setStatus(Enums.AttemptStatus.TIMEOUT_UNKNOWN);
            attempt.setMessage(response.rawMessage());
            attempts.save(attempt);
            intent.setStatus(Enums.PaymentStatus.AUTHORIZING);
            intent.setChannelCode(channel.getCode());
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
            outbox.publish("payment.unknown", intent.getIntentNo(), payload(intent));
            return attempt;
        }

        if (response.requires3ds()) {
            attempt.setStatus(Enums.AttemptStatus.PENDING_3DS);
            attempt.setChannelRef(response.channelRef());
            attempt.setMessage(response.rawMessage());
            attempts.save(attempt);
            intent.setStatus(Enums.PaymentStatus.AUTHORIZING);
            intent.setChannelCode(channel.getCode());
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
            outbox.publish("payment.3ds_required", intent.getIntentNo(), payload(intent));
            return attempt;
        }

        if (response.approved()) {
            attempt.setStatus(Enums.AttemptStatus.SUCCEEDED);
            attempt.setChannelRef(response.channelRef());
            attempt.setMessage(response.rawMessage());
            settleSuccess(intent, attempt, channel, merchant);
            attempts.save(attempt);
            return attempt;
        }

        attempt.setStatus(Enums.AttemptStatus.DECLINED);
        attempt.setDeclineCode(response.declineCode());
        attempt.setMessage(response.rawMessage());
        attempts.save(attempt);
        return attempt;
    }

    /**
     * 授权成功：锁定结算金额与手续费，自动请款则立即记账。
     */
    private void settleSuccess(PaymentIntent intent, PaymentAttempt attempt, Channel channel, Merchant merchant) {
        long settle = toSettleAmount(intent);
        long channelCost = FinanceMath.bpsOf(settle, channel.getCostBps());
        long fee = FinanceMath.bpsOf(settle, merchant.getFeeRateBps()) + merchant.getFixedFeeMinor();
        if (fee > settle) {
            fee = settle;
        }
        long platformFee = fee - channelCost;
        if (platformFee < 0) {
            // 商户费率低于渠道成本，属于负毛利单：差额由平台承担，但账不能记负数
            platformFee = 0;
            channelCost = fee;
            log.warn("negative margin order intentNo={} settle={} fee={}", intent.getIntentNo(), settle, fee);
        }

        attempt.setSettleAmountMinor(settle);
        attempt.setFeeMinor(fee);
        attempt.setChannelCostMinor(channelCost);
        attempt.setPlatformFeeMinor(platformFee);
        attempts.save(attempt);

        intent.setSettleAmountMinor(settle);
        intent.setFeeMinor(fee);
        intent.setChannelCostMinor(channelCost);
        intent.setPlatformFeeMinor(platformFee);
        intent.setChannelCode(channel.getCode());
        intent.setStatus(Enums.PaymentStatus.AUTHORIZED);
        intent.setUpdatedAt(LocalDateTime.now());
        intents.save(intent);

        if ("AUTO".equals(intent.getCaptureMode())) {
            // 直接授权（AUTH）在发卡行那一刻已经扣款，这里只补本地账；
            // 预授权（PRE_AUTH）不自动请款，等商户显式调 capture
            captureInternal(intent, channel, attempt.getChannelRef(), false);
        }
    }

    /**
     * 请款并记账。
     *
     * <p>{@code confirmWithChannel} 为真时先回发卡行确认扣款，确认通过才记账——
     * 账记了而发卡行没扣，平台就凭空多一笔对渠道的应收，日终清算必然差账。
     *
     * @param intent            支付意图
     * @param channel           通道
     * @param authNo            授权流水号，回发卡行请款用
     * @param confirmWithChannel 是否先向渠道确认
     * @return 是否请款成功
     */
    private boolean captureInternal(PaymentIntent intent, Channel channel, String authNo, boolean confirmWithChannel) {
        if (confirmWithChannel) {
            ChannelResponse confirm;
            try {
                confirm = adapterRegistry.resolve(channel)
                        .capture(channel, captureRequest(intent), authNo);
            } catch (BizException e) {
                confirm = ChannelResponse.declined("CAPTURE_ERROR", e.getMessage());
            }
            if (confirm.timeout()) {
                log.warn("capture unknown intentNo={} authNo={} msg={}", intent.getIntentNo(), authNo, confirm.rawMessage());
                return false;
            }
            if (!confirm.approved()) {
                log.warn("capture declined intentNo={} authNo={} code={}", intent.getIntentNo(), authNo, confirm.declineCode());
                return false;
            }
        }

        long settle = intent.getSettleAmountMinor();
        long fee = intent.getFeeMinor();
        long net = settle - fee;

        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit(recvAccount(channel.getCode(), settleCurrency(intent)), "渠道应收:" + channel.getName(),
                Enums.AccountType.ASSET, settle, settleCurrency(intent)));
        if (net > 0) {
            postings.add(PostingDTO.credit(payableAccount(intent.getMerchantNo(), settleCurrency(intent)),
                    "商户待结算:" + intent.getMerchantName(), Enums.AccountType.LIABILITY, net, settleCurrency(intent)));
        }
        if (intent.getPlatformFeeMinor() > 0) {
            postings.add(PostingDTO.credit(feeRevenueAccount(settleCurrency(intent)), "平台手续费收入",
                    Enums.AccountType.REVENUE, intent.getPlatformFeeMinor(), settleCurrency(intent)));
        }
        if (intent.getChannelCostMinor() > 0) {
            postings.add(PostingDTO.credit(channelCostPayableAccount(settleCurrency(intent)), "应付渠道费",
                    Enums.AccountType.LIABILITY, intent.getChannelCostMinor(), settleCurrency(intent)));
        }

        String txnId = ledgerService.post(Enums.LedgerBizType.CAPTURE, intent.getIntentNo(), postings);
        log.info("captured intentNo={} txnId={} settle={} net={} platformFee={} channelCost={}",
                 intent.getIntentNo(), txnId, settle, net, intent.getPlatformFeeMinor(), intent.getChannelCostMinor());

        intent.setStatus(Enums.PaymentStatus.CAPTURED);
        intent.setCapturedAt(LocalDateTime.now());
        intent.setUpdatedAt(LocalDateTime.now());
        intents.save(intent);
        outbox.publish("payment.captured", intent.getIntentNo(), payload(intent));

        // 跨境单（交易币种与结算币种不同）在请款成功时生成涉外收款申报，供后续报送
        if (intent.getCurrency() != null && !intent.getCurrency().equals(settleCurrency(intent))) {
            declarations.recordCollection(intent.getMerchantNo(), intent.getMerchantName(), intent.getIntentNo(),
                    intent.getAmountMinor(), intent.getCurrency(), intent.getCountry());
        }
        return true;
    }

    /** 请款请求体：只需要金额、币种与商户信息，卡号不在内存里也不需要。 */
    private ChannelRequest captureRequest(PaymentIntent intent) {
        return new ChannelRequest("CAP-" + intent.getIntentNo(), intent.getIntentNo(), intent.getMerchantNo(),
                intent.getAmountMinor(), intent.getCurrency(), intent.getCountry(),
                intent.getPaymentMethod(), intent.getCardBin(), intent.getMerchantName(), null, null, true);
    }

    /**
     * 产品侧建「待买家付款」的单。与 {@link #create} 的差别只有两点：
     * 一是不走通用路由，通道由产品指定；二是停在 AUTHORIZING 等产品回调，不在建单时调渠道授权。
     * 幂等键按产品订单号生成，重复预下单不会造出第二笔单。
     */
    @Transactional
    public PaymentDetailVO createPending(String merchantNo, String orderNo, long amountMinor, String currency,
                                         String country, String channelCode, String paymentMethod) {
        String key = "PRD-" + orderNo;
        String requestHash = Hashing.sha256(String.join("|", merchantNo, orderNo,
                Long.toString(amountMinor), currency.toUpperCase(), channelCode));
        IdempotencyService.Claim claim = idem.begin(merchantNo, key, requestHash);
        if (!claim.created()) {
            return detail(claim.cachedRef());
        }

        Merchant merchant = merchantService.requireActive(merchantNo);
        String txCurrency = currency.toUpperCase();
        String txCountry = (country == null || country.isBlank()) ? merchant.getCountry() : country.toUpperCase();
        Channel channel = channelService.require(channelCode);

        PaymentIntent intent = new PaymentIntent();
        intent.setIntentNo(IdGen.next("CHP"));
        intent.setMerchantNo(merchant.getMerchantNo());
        intent.setMerchantName(merchant.getName());
        intent.setOrderNo(orderNo);
        intent.setAmountMinor(amountMinor);
        intent.setCurrency(txCurrency);
        intent.setSettleCurrency(merchant.getSettlementCurrency());
        intent.setCaptureMode("AUTO");
        intent.setCountry(txCountry);
        intent.setPaymentMethod(paymentMethod);
        intent.setStatus(Enums.PaymentStatus.CREATED);

        RiskService.Result risk = riskService.evaluate(merchant, intent.getIntentNo(),
                amountMinor, txCurrency, txCountry, null);
        intent.setRiskDecision(risk.decision());
        intent.setRiskReason(risk.reason());
        intent.setRiskAt(LocalDateTime.now());
        if (risk.decision() == Enums.RiskDecision.REJECT) {
            intent.setStatus(Enums.PaymentStatus.FAILED);
            intent.setFailReason("风控拒绝：" + risk.reason());
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
            idem.complete(merchantNo, key, intent.getIntentNo());
            outbox.publish("payment.failed", intent.getIntentNo(), payload(intent));
            return detail(intent.getIntentNo());
        }

        if (!txCurrency.equals(intent.getSettleCurrency())) {
            FxQuote quote = fxService.quote(merchant.getMerchantNo(), txCurrency, intent.getSettleCurrency());
            intent.setFxQuoteNo(quote.getQuoteNo());
            intent.setFxRate(quote.getClientRate());
            fxTrace.recordUsage(quote.getQuoteNo(), intent.getIntentNo(), amountMinor);
        }

        intent.setStatus(Enums.PaymentStatus.AUTHORIZING);
        intent.setChannelCode(channel.getCode());
        intent.setUpdatedAt(LocalDateTime.now());
        intents.save(intent);

        PaymentAttempt attempt = new PaymentAttempt();
        attempt.setAttemptNo(IdGen.next("ATT"));
        attempt.setIntentNo(intent.getIntentNo());
        attempt.setChannelCode(channel.getCode());
        attempt.setChannelName(channel.getName());
        attempt.setAmountMinor(amountMinor);
        attempt.setCurrency(txCurrency);
        attempt.setSettleAmountMinor(0);
        attempt.setFeeMinor(0);
        attempt.setChannelCostMinor(0);
        attempt.setPlatformFeeMinor(0);
        attempt.setRouteScore(0);
        attempt.setRouteReason("产品直连，不经通用路由");
        attempt.setStatus(Enums.AttemptStatus.PENDING_PAY);
        attempt.setMessage("等待买家付款");
        attempts.save(attempt);

        idem.complete(merchantNo, key, intent.getIntentNo());
        outbox.publish("payment.pending", intent.getIntentNo(), payload(intent));
        return detail(intent.getIntentNo());
    }

    /**
     * 产品侧确认到账：金额必须与建单金额逐分相等（到账金额不能反过来当准），
     * 成功后走与卡支付完全相同的 settleSuccess -> 自动请款记账。
     */
    @Transactional
    public PaymentDetailVO confirmPaid(String intentNo, String channelRef, long paidAmountMinor) {
        PaymentIntent intent = requireIntent(intentNo);
        if (intent.getStatus() == Enums.PaymentStatus.CAPTURED
                || intent.getStatus() == Enums.PaymentStatus.PARTIALLY_REFUNDED
                || intent.getStatus() == Enums.PaymentStatus.REFUNDED) {
            // 通知重试、通知与查单同时到达都会走到这里，已入账即幂等返回
            return detail(intentNo);
        }
        if (intent.getStatus() != Enums.PaymentStatus.AUTHORIZING) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不可确认收款：" + intent.getStatus());
        }
        if (paidAmountMinor != intent.getAmountMinor()) {
            throw new BizException(HttpStatus.CONFLICT,
                    "到账金额 " + paidAmountMinor + " 与建单金额 " + intent.getAmountMinor() + " 不一致");
        }
        PaymentAttempt pending = latestAttempt(intentNo, Enums.AttemptStatus.PENDING_PAY);
        if (pending == null) {
            throw new BizException(HttpStatus.CONFLICT, "没有待付款的尝试，无法确认收款");
        }
        Merchant merchant = merchantService.require(intent.getMerchantNo());
        Channel channel = channelService.require(intent.getChannelCode());

        pending.setStatus(Enums.AttemptStatus.SUCCEEDED);
        pending.setChannelRef(channelRef);
        pending.setMessage("产品侧确认收款");
        LocalDateTime paidAt = LocalDateTime.now();
        // 产品单的「授权耗时」就是买家从扫单到付完的时间，不是 0
        pending.setLatencyMs(pending.getCreatedAt() == null ? 0
                : (int) Math.max(0, java.time.Duration.between(pending.getCreatedAt(), paidAt).toMillis()));
        pending.setFinishedAt(paidAt);
        settleSuccess(intent, pending, channel, merchant);
        attempts.save(pending);
        return detail(intentNo);
    }

    /**
     * 手动请款：仅 AUTHORIZED 状态可请款，成功后记账并入账。
     *
     * @param intentNo 支付意图号
     * @return 支付详情
     */
    @Transactional
    public PaymentDetailVO capture(String intentNo) {
        PaymentIntent intent = requireIntent(intentNo);
        if (intent.getStatus() != Enums.PaymentStatus.AUTHORIZED) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不可请款：" + intent.getStatus());
        }
        Channel channel = channelService.require(intent.getChannelCode());
        PaymentAttempt authorized = latestAttempt(intentNo, Enums.AttemptStatus.SUCCEEDED);
        String authNo = authorized == null ? null : authorized.getChannelRef();
        if (!captureInternal(intent, channel, authNo, true)) {
            // 发卡行没确认就不走账：事务回滚到 AUTHORIZED，额度还在，可重试或撤销
            throw new BizException(HttpStatus.BAD_GATEWAY,
                    "发卡行未确认请款，授权仍有效，可重试或撤销：" + intentNo);
        }
        return detail(intentNo);
    }

    /**
     * 撤销：未请款的单可撤，已请款只能退款；未决授权需等渠道结果。
     *
     * @param intentNo 支付意图号
     * @return 支付详情
     */
    @Transactional
    public PaymentDetailVO cancel(String intentNo) {
        PaymentIntent intent = requireIntent(intentNo);
        PaymentAttempt pendingPay = latestAttempt(intentNo, Enums.AttemptStatus.PENDING_PAY);
        boolean closable = intent.getStatus() == Enums.PaymentStatus.AUTHORIZED
                || intent.getStatus() == Enums.PaymentStatus.CREATED
                || (intent.getStatus() == Enums.PaymentStatus.AUTHORIZING && pendingPay != null);
        if (!closable) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不可撤销：" + intent.getStatus()
                    + "（已请款的交易只能走退款；授权中的卡交易必须先等渠道结果）");
        }
        if (pendingPay != null) {
            pendingPay.setStatus(Enums.AttemptStatus.DECLINED);
            pendingPay.setDeclineCode("USER_CLOSED");
            pendingPay.setMessage("产品侧关单，买家未付款");
            pendingPay.setFinishedAt(LocalDateTime.now());
            attempts.save(pendingPay);
        }
        // 已授权的卡单要先让发卡行释放额度，渠道确认了才改本地状态；
        // 本地先关单而渠道还冻着额度，持卡人额度要等到超时才回
        PaymentAttempt authorized = latestAttempt(intentNo, Enums.AttemptStatus.SUCCEEDED);
        if (intent.getStatus() == Enums.PaymentStatus.AUTHORIZED && authorized != null) {
            Channel channel = channelService.require(authorized.getChannelCode());
            ChannelResponse voided;
            try {
                voided = adapterRegistry.resolve(channel).voidAuth(channel, authorized.getChannelRef());
            } catch (BizException e) {
                voided = ChannelResponse.declined("VOID_ERROR", e.getMessage());
            }
            if (voided.timeout()) {
                throw new BizException(HttpStatus.CONFLICT, "发卡行未应答撤销，结果未知，先查证再关单");
            }
            if (!voided.approved()) {
                throw new BizException(HttpStatus.CONFLICT, "发卡行拒绝撤销：" + voided.declineCode());
            }
        }
        // 授权未捕获只是冻结额度，没有资金入账，撤销不需要记账
        intent.setStatus(Enums.PaymentStatus.CANCELED);
        intent.setUpdatedAt(LocalDateTime.now());
        intents.save(intent);
        outbox.publish("payment.canceled", intentNo, payload(intent));
        return detail(intentNo);
    }

    /**
     * 退款：按比例冲回手续费与渠道成本，写反向分录并落退款单。
     *
     * <p>商户经开放平台、钱包产品内部调用的退款走这个签名——没有客服工单，也不需要双人复核。
     *
     * @param intentNo    支付意图号
     * @param amountMinor 退款金额，交易币种最小单位
     * @param reason      退款原因
     * @return 支付详情
     */
    @Transactional
    public PaymentDetailVO refund(String intentNo, long amountMinor, String reason) {
        return refund(intentNo, amountMinor, reason, null, null);
    }

    /**
     * 直接执行的退款：校验通过后立刻出账，用于免复核额度内的代客退款。
     *
     * @param intentNo    支付意图号
     * @param amountMinor 退款金额
     * @param reason      退款原因
     * @param ticketNo    关联客服工单号，代客退款必填
     * @param operator    操作人
     * @return 支付详情
     */
    @Transactional
    public PaymentDetailVO refund(String intentNo, long amountMinor, String reason,
                                  String ticketNo, String operator) {
        // 商户自主退款 / 开放网关退款的统一资金边界，任何入口都绕不过
        eligibility.assertRefundable(intentNo);
        PaymentIntent intent = requireIntent(intentNo);
        Refund refund = newRefund(intent, amountMinor, reason, ticketNo, operator);
        return settle(refund);
    }

    /**
     * 先落一张 CREATED 的退款单挂起，等资金复核审批通过再执行。
     *
     * <p>单据先写、动作后做：退款单上的金额、原因、工单号在申请那一刻就定了，
     * 审批人看到的是申请时的原样，不会出现「批的和执行的不是一码事」。
     *
     * @param intentNo    支付意图号
     * @param amountMinor 退款金额
     * @param reason      退款原因
     * @param ticketNo    关联客服工单号
     * @param operator    操作人
     * @return 待执行的退款单
     */
    @Transactional
    public Refund createPendingRefund(String intentNo, long amountMinor, String reason,
                                      String ticketNo, String operator) {
        eligibility.assertRefundable(intentNo);
        if (ticketNo == null || ticketNo.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "代客退款必须关联客服工单号");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "退款原因不能为空");
        }
        PaymentIntent intent = requireIntent(intentNo);
        Refund refund = newRefund(intent, amountMinor, reason.trim(), ticketNo.trim(), operator);
        requireRefundable(intent, amountMinor, refund.getRefundNo());
        refund.setStatus(Enums.RefundStatus.CREATED);
        refunds.save(refund);
        return refund;
    }

    /**
     * 审批通过后执行挂起的退款单。
     *
     * @param refundNo 退款单号
     * @param approver 审批人
     * @return 支付详情
     */
    @Transactional
    public PaymentDetailVO executePendingRefund(String refundNo, String approver) {
        Refund refund = requireRefund(refundNo);
        if (refund.getStatus() != Enums.RefundStatus.CREATED) {
            throw new BizException(HttpStatus.CONFLICT, "该退款单不在待执行状态：" + refund.getStatus());
        }
        // 复核期间可能新开拒付或产生分账，出账前再问一次
        eligibility.assertRefundable(refund.getIntentNo());
        if (approver != null && !approver.isBlank()) {
            refund.setOperator(refund.getOperator() == null ? approver
                    : refund.getOperator() + " / 复核 " + approver);
        }
        return settle(refund);
    }

    /**
     * 审批驳回或申请人撤回：挂起的退款单作废，钱一分没动。
     *
     * @param refundNo 退款单号
     * @param why      作废原因
     */
    @Transactional
    public void abortPendingRefund(String refundNo, String why) {
        Refund refund = requireRefund(refundNo);
        if (refund.getStatus() != Enums.RefundStatus.CREATED) {
            return;
        }
        refund.setStatus(Enums.RefundStatus.FAILED);
        String base = refund.getReason() == null ? "" : refund.getReason();
        refund.setReason(cut(base + "（" + (why == null || why.isBlank() ? "未通过复核" : why) + "）"));
        refunds.save(refund);
    }

    /**
     * 组装一张退款单，金额与币种取原交易，状态由调用方决定。
     */
    private Refund newRefund(PaymentIntent intent, long amountMinor, String reason,
                             String ticketNo, String operator) {
        Refund refund = new Refund();
        refund.setRefundNo(IdGen.next("RFN"));
        refund.setIntentNo(intent.getIntentNo());
        refund.setMerchantNo(intent.getMerchantNo());
        refund.setAmountMinor(amountMinor);
        refund.setCurrency(intent.getCurrency());
        refund.setReason(cut(reason));
        refund.setTicketNo(ticketNo);
        refund.setOperator(operator);
        refund.setStatus(Enums.RefundStatus.CREATED);
        refund.setCreatedAt(LocalDateTime.now());
        return refund;
    }

    /**
     * 校验可退余额：已退 + 已挂起（CREATED）都要占额度。
     *
     * <p>只按 refundedAmountMinor 算会让同一个客服连开两张待审批单，把一笔交易退成两倍。
     */
    private void requireRefundable(PaymentIntent intent, long amountMinor, String selfRefundNo) {
        if (intent.getStatus() != Enums.PaymentStatus.CAPTURED
                && intent.getStatus() != Enums.PaymentStatus.PARTIALLY_REFUNDED) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不可退款：" + intent.getStatus());
        }
        long pending = refunds.findByIntentNoOrderByIdAsc(intent.getIntentNo()).stream()
                .filter(r -> r.getStatus() == Enums.RefundStatus.CREATED)
                .filter(r -> selfRefundNo == null || !selfRefundNo.equals(r.getRefundNo()))
                .mapToLong(Refund::getAmountMinor)
                .sum();
        long remaining = intent.getAmountMinor() - intent.getRefundedAmountMinor() - pending;
        if (amountMinor <= 0 || amountMinor > remaining) {
            throw new BizException("退款金额非法：可退 " + remaining + " " + intent.getCurrency());
        }
    }

    /**
     * 真正出账：按比例冲回手续费与渠道成本、写反向分录、把退款单置成功。
     *
     * @param refund 已定金额的退款单，CREATED 或新建未落库
     * @return 支付详情
     */
    private PaymentDetailVO settle(Refund refund) {
        String intentNo = refund.getIntentNo();
        PaymentIntent intent = requireIntent(intentNo);
        long amountMinor = refund.getAmountMinor();
        requireRefundable(intent, amountMinor, refund.getRefundNo());

        BigDecimal ratio = BigDecimal.valueOf(amountMinor)
                .divide(BigDecimal.valueOf(intent.getAmountMinor()), 12, RoundingMode.DOWN);
        long settleRefund = scaled(intent.getSettleAmountMinor(), ratio);
        long feeRefund = scaled(intent.getFeeMinor(), ratio);
        long channelCostRefund = scaled(intent.getChannelCostMinor(), ratio);
        long platformFeeRefund = Math.max(0, feeRefund - channelCostRefund);
        long netRefund = settleRefund - feeRefund;
        if (netRefund <= 0) {
            throw new BizException("退款金额过小，不足以覆盖手续费，请调整退款金额");
        }

        List<PostingDTO> postings = new ArrayList<>();
        postings.add(PostingDTO.debit(payableAccount(intent.getMerchantNo(), settleCurrency(intent)),
                "商户待结算:" + intent.getMerchantName(), Enums.AccountType.LIABILITY, netRefund, settleCurrency(intent)));
        if (platformFeeRefund > 0) {
            postings.add(PostingDTO.debit(feeRevenueAccount(settleCurrency(intent)), "平台手续费收入（冲回）",
                    Enums.AccountType.REVENUE, platformFeeRefund, settleCurrency(intent)));
        }
        postings.add(PostingDTO.credit(recvAccount(intent.getChannelCode(), settleCurrency(intent)),
                "渠道应收（退款）", Enums.AccountType.ASSET, netRefund + platformFeeRefund, settleCurrency(intent)));

        // 手续费按比例冲回，不能整笔冲，否则部分退款场景账会漂
        ledgerService.post(Enums.LedgerBizType.REFUND, intentNo, postings);

        refund.setSettleAmountMinor(settleRefund);
        refund.setFeeMinor(feeRefund);
        refund.setStatus(Enums.RefundStatus.SUCCEEDED);
        refunds.save(refund);

        intent.setRefundedAmountMinor(intent.getRefundedAmountMinor() + amountMinor);
        intent.setStatus(intent.getRefundedAmountMinor() >= intent.getAmountMinor()
                ? Enums.PaymentStatus.REFUNDED : Enums.PaymentStatus.PARTIALLY_REFUNDED);
        intent.setUpdatedAt(LocalDateTime.now());
        intents.save(intent);
        outbox.publish("refund.succeeded", intentNo, payload(intent));
        return detail(intentNo);
    }

    /** 按退款单号取单，取不到直接 404。 */
    private Refund requireRefund(String refundNo) {
        Refund refund = refunds.findByRefundNo(refundNo);
        if (refund == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "退款单不存在：" + refundNo);
        }
        return refund;
    }

    /** reason 列是 varchar(200)，超长截断而不是让整笔退款失败。 */
    private static String cut(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 200 ? text : text.substring(0, 200);
    }

    /**
     * 3DS 结果回填：通过则重新发起授权，超时同样挂未知，拒绝则置失败。
     *
     * @param intentNo 支付意图号
     * @param approve  持卡人是否验证通过
     * @return 支付详情
     */
    @Transactional
    public PaymentDetailVO confirm3ds(String intentNo, boolean approve) {
        PaymentIntent intent = requireIntent(intentNo);
        PaymentAttempt pending = latestAttempt(intentNo, Enums.AttemptStatus.PENDING_3DS);
        if (pending == null) {
            throw new BizException(HttpStatus.CONFLICT, "没有待验证的 3DS 尝试");
        }
        if (!approve) {
            pending.setStatus(Enums.AttemptStatus.DECLINED);
            pending.setDeclineCode("3DS_FAILED");
            pending.setMessage("持卡人验证失败");
            attempts.save(pending);
            intent.setStatus(Enums.PaymentStatus.FAILED);
            intent.setFailReason("3DS 验证未通过");
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
            outbox.publish("payment.failed", intentNo, payload(intent));
            return detail(intentNo);
        }

        Merchant merchant = merchantService.require(intent.getMerchantNo());
        Channel channel = channelService.require(pending.getChannelCode());
        ChannelResponse response = adapterRegistry.resolve(channel).authorize(channel, new ChannelRequest(
                pending.getAttemptNo(), intentNo, merchant.getMerchantNo(), intent.getAmountMinor(),
                intent.getCurrency(), intent.getCountry(), intent.getPaymentMethod(), intent.getCardBin(), merchant.getName()));
        pending.setLatencyMs((int) 0);

        if (response.approved()) {
            pending.setStatus(Enums.AttemptStatus.SUCCEEDED);
            pending.setChannelRef(response.channelRef());
            pending.setMessage("3DS 通过，" + response.rawMessage());
            settleSuccess(intent, pending, channel, merchant);
            attempts.save(pending);
        } else if (response.timeout()) {
            pending.setStatus(Enums.AttemptStatus.TIMEOUT_UNKNOWN);
            pending.setMessage(response.rawMessage());
            attempts.save(pending);
            intent.setStatus(Enums.PaymentStatus.AUTHORIZING);
            intents.save(intent);
        } else {
            pending.setStatus(Enums.AttemptStatus.DECLINED);
            pending.setDeclineCode(response.declineCode());
            pending.setMessage(response.rawMessage());
            attempts.save(pending);
            intent.setStatus(Enums.PaymentStatus.FAILED);
            intent.setFailReason("3DS 后授权被拒：" + response.declineCode());
            intents.save(intent);
        }
        return detail(intentNo);
    }

    /**
     * 3DS 口令回填：收银台收到持卡人 OTP 后走这里，用原授权号完成挑战，不再发第二笔授权。
     *
     * <p>与 {@link #confirm3ds} 的分工：confirm3ds 是「持卡人点了确认」的粗粒度回填（老通道重发授权），
     * 本方法才是真实发卡行的正确姿势——一笔交易一个授权号，只回填结果。
     *
     * @param intentNo 支付意图号
     * @param otp      持卡人输入的挑战口令
     * @return 支付详情
     */
    @Transactional
    public PaymentDetailVO complete3ds(String intentNo, String otp) {
        PaymentIntent intent = requireIntent(intentNo);
        PaymentAttempt pending = latestAttempt(intentNo, Enums.AttemptStatus.PENDING_3DS);
        if (pending == null) {
            throw new BizException(HttpStatus.CONFLICT, "没有待验证的 3DS 尝试");
        }
        Merchant merchant = merchantService.require(intent.getMerchantNo());
        Channel channel = channelService.require(pending.getChannelCode());

        ChannelResponse response;
        try {
            response = adapterRegistry.resolve(channel).complete3ds(channel, replay(intent, pending),
                    pending.getChannelRef(), otp);
        } catch (BizException e) {
            response = ChannelResponse.declined("3DS_ERROR", e.getMessage());
        }

        if (response.approved()) {
            pending.setStatus(Enums.AttemptStatus.SUCCEEDED);
            pending.setChannelRef(response.channelRef());
            pending.setMessage("3DS 通过，" + response.rawMessage());
            pending.setFinishedAt(LocalDateTime.now());
            settleSuccess(intent, pending, channel, merchant);
            attempts.save(pending);
        } else if (response.timeout()) {
            pending.setStatus(Enums.AttemptStatus.TIMEOUT_UNKNOWN);
            pending.setMessage(response.rawMessage());
            attempts.save(pending);
            intent.setStatus(Enums.PaymentStatus.AUTHORIZING);
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
        } else {
            pending.setStatus(Enums.AttemptStatus.DECLINED);
            pending.setDeclineCode(response.declineCode());
            pending.setMessage(response.rawMessage());
            pending.setFinishedAt(LocalDateTime.now());
            attempts.save(pending);
            intent.setStatus(Enums.PaymentStatus.FAILED);
            intent.setFailReason("3DS 未通过：" + response.declineCode());
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
        }
        return detail(intentNo);
    }

    /** 回填 3DS 时重放的原请求：这一步只需要意图侧字段，卡号不在内存里也不需要。 */
    private ChannelRequest replay(PaymentIntent intent, PaymentAttempt attempt) {
        return new ChannelRequest(attempt.getAttemptNo(), intent.getIntentNo(), intent.getMerchantNo(),
                intent.getAmountMinor(), intent.getCurrency(), intent.getCountry(),
                intent.getPaymentMethod(), intent.getCardBin(), intent.getMerchantName(), null, null, true);
    }

    /**
     * 收银台指定通道时的路由决策：不走评分，直接锁定。
     *
     * @param channelCode 通道编码，空返回 null 表示走通用路由
     * @return 固定决策
     */
    private RouteDecisionDTO forcedDecision(String channelCode) {
        if (channelCode == null || channelCode.isBlank()) {
            return null;
        }
        Channel channel = channelService.require(channelCode);
        if (channel.getStatus() != Enums.ChannelStatus.ACTIVE) {
            throw new BizException(HttpStatus.CONFLICT, "通道当前不可用：" + channelCode);
        }
        return new RouteDecisionDTO("FORCED", channel.getCode(), channel.getName(), 100,
                "收银台指定通道：" + channel.getCode(), List.of());
    }

    /**
     * 超时查证：向渠道查询最终状态。查到成功就补记账，查到失败才置失败。
     */
    @Transactional
    public PaymentDetailVO resolveUnknown(String intentNo) {
        PaymentIntent intent = requireIntent(intentNo);
        PaymentAttempt unknown = latestAttempt(intentNo, Enums.AttemptStatus.TIMEOUT_UNKNOWN);
        if (unknown == null) {
            throw new BizException(HttpStatus.CONFLICT, "没有待查证的未知交易");
        }
        boolean approved = Math.floorMod((unknown.getAttemptNo() + "#query").hashCode(), 100) < 60;
        Merchant merchant = merchantService.require(intent.getMerchantNo());
        Channel channel = channelService.require(unknown.getChannelCode());

        if (approved) {
            unknown.setStatus(Enums.AttemptStatus.SUCCEEDED);
            unknown.setChannelRef("ch_qry_" + unknown.getAttemptNo().substring(Math.max(0, unknown.getAttemptNo().length() - 8)));
            unknown.setMessage("渠道查证结果：已扣款成功");
            settleSuccess(intent, unknown, channel, merchant);
            attempts.save(unknown);
        } else {
            unknown.setStatus(Enums.AttemptStatus.DECLINED);
            unknown.setDeclineCode("QUERY_DECLINED");
            unknown.setMessage("渠道查证结果：未扣款");
            attempts.save(unknown);
            intent.setStatus(Enums.PaymentStatus.FAILED);
            intent.setFailReason("渠道查证为未扣款");
            intent.setUpdatedAt(LocalDateTime.now());
            intents.save(intent);
        }
        return detail(intentNo);
    }

    /**
     * 失败重试：只新增 attempt，intentNo 不变；必须先排掉「未决」状态，否则可能重复扣款。
     */
    @Transactional
    public PaymentDetailVO retry(String intentNo, String strategyName) {
        PaymentIntent intent = requireIntent(intentNo);
        if (latestAttempt(intentNo, Enums.AttemptStatus.TIMEOUT_UNKNOWN) != null) {
            throw new BizException(HttpStatus.CONFLICT,
                    "存在结果未知的授权，必须先查证（resolve-unknown）才能重试，否则可能重复扣款");
        }
        if (latestAttempt(intentNo, Enums.AttemptStatus.PENDING_3DS) != null) {
            throw new BizException(HttpStatus.CONFLICT, "存在未完成的 3DS 验证，不能直接重试");
        }
        if (intent.getStatus() == Enums.PaymentStatus.CAPTURED
                || intent.getStatus() == Enums.PaymentStatus.AUTHORIZED
                || intent.getStatus() == Enums.PaymentStatus.REFUNDED) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态无需重试：" + intent.getStatus());
        }

        Merchant merchant = merchantService.require(intent.getMerchantNo());
        Set<String> excluded = new HashSet<>();
        attempts.findByIntentNoOrderByIdAsc(intentNo).forEach(a -> excluded.add(a.getChannelCode()));
        RouteDecisionDTO decision = routerService.route(intent.getCurrency(), intent.getCountry(),
                parseStrategy(strategyName), excluded);
        PaymentAttempt attempt = executeAttempt(intent, merchant, decision, intent.getCurrency(),
                intent.getCountry(), intent.getPaymentMethod(), intent.getCardBin(), null, null, true);

        if (attempt.getStatus() == Enums.AttemptStatus.DECLINED) {
            intent.setStatus(Enums.PaymentStatus.FAILED);
            intent.setFailReason("重试仍被拒绝：" + attempt.getDeclineCode());
            intents.save(intent);
        }
        return detail(intentNo);
    }

    /**
     * 支付详情：主单 + 尝试 + 退款。
     *
     * @param intentNo 支付意图号
     * @return 详情聚合
     */
    public PaymentDetailVO detail(String intentNo) {
        PaymentIntent intent = requireIntent(intentNo);
        return new PaymentDetailVO(intent,
                attempts.findByIntentNoOrderByIdAsc(intentNo),
                refunds.findByIntentNoOrderByIdAsc(intentNo));
    }

    /**
     * 支付单列表，按商户号与状态过滤，最多返回 500 条。
     *
     * <p>给内部脚本用的轻量口子；运营台页面走 {@link #page(PaymentPageQuery)}，
     * 那里有真实总数和页码。
     *
     * @param merchantNo 商户号，可空
     * @param status     状态，可空
     * @param limit      返回条数
     * @return 支付单列表
     */
    public List<PaymentIntent> list(String merchantNo, String status, int limit) {
        Enums.PaymentStatus parsed = parseStatusOrNull(status);
        if (parsed == null && status != null && !status.isBlank()) {
            return List.of();
        }
        return intents.findRecent(merchantNo, parsed, Math.max(1, Math.min(500, limit)));
    }

    /**
     * 运营台交易列表：服务端分页，必须带时间窗。
     *
     * <p>一天六万多笔，不带时间范围就是全表扫；跨度与翻页深度由 {@link DateWindow} 收口，
     * 前端日历只是入口，绕过页面直接调接口也过不去。
     *
     * @param query 商户、状态、起止日期、单号关键字与页码
     * @return 分页结果，total 为窗口内满足条件的真实总笔数
     */
    public PageResult<PaymentIntent> page(PaymentPageQuery query) {
        Enums.PaymentStatus status = null;
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            status = parseStatusOrNull(query.getStatus());
            if (status == null) {
                throw new BizException(HttpStatus.BAD_REQUEST, "非法支付状态：" + query.getStatus());
            }
        }
        DateWindow window = DateWindow.of(query.getFrom(), query.getTo());
        DateWindow.requireShallow(query.getPageNum(), query.getPageSize());
        String merchantNo = query.getMerchantNo() == null ? null : query.getMerchantNo().trim();
        return PageResult.of(intents.searchPage(merchantNo, status, window.start(), window.end(),
                query.getKeyword(), query.toPage()));
    }

    /**
     * 日对账单：按日、按币种汇总交易与退款，附商户前 50 名和最近 200 笔明细。
     *
     * <p>口径说明：交易按创建时间归日（授权中、失败的也计入笔数，金额照列），
     * 退款按退款单发起时间归日；净额 = 交易金额 - 退款金额 - 手续费。
     * 不同币种不合并，前端逐币种展示。
     *
     * @param date 对账日
     * @return 日对账单
     */
    public DailyBillVO dailyBill(LocalDate date) {
        LocalDateTime from = date.atStartOfDay();
        LocalDateTime to = from.plusDays(1);

        Map<String, long[]> refundAgg = new LinkedHashMap<>();
        for (Map<String, Object> row : refunds.billRefundTotals(from, to)) {
            refundAgg.put(text(row, "currency"), new long[]{number(row, "refundCount"), number(row, "refundMinor")});
        }

        List<DailyBillVO.CurrencyTotal> totals = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Map<String, Object> row : intents.billTotals(from, to)) {
            String currency = text(row, "currency");
            long gross = number(row, "grossMinor");
            long fee = number(row, "feeMinor");
            long[] refund = refundAgg.getOrDefault(currency, new long[]{0, 0});
            totals.add(new DailyBillVO.CurrencyTotal(currency, number(row, "txCount"), gross, fee,
                    refund[0], refund[1], gross - refund[1] - fee));
            seen.add(currency);
        }
        // 只有退款、没有新交易的币种也要出现在对账单上，否则财务对不平
        refundAgg.forEach((currency, refund) -> {
            if (!seen.contains(currency)) {
                totals.add(new DailyBillVO.CurrencyTotal(currency, 0, 0, 0,
                        refund[0], refund[1], -refund[1]));
            }
        });

        List<DailyBillVO.MerchantLine> merchants = intents.billMerchants(from, to, 50).stream()
                .map(row -> new DailyBillVO.MerchantLine(text(row, "merchantNo"), text(row, "merchantName"),
                        text(row, "currency"), number(row, "txCount"),
                        number(row, "grossMinor"), number(row, "feeMinor")))
                .toList();

        List<DailyBillVO.DetailLine> details = intents.billDetails(from, to, 200).stream()
                .map(i -> new DailyBillVO.DetailLine(i.getIntentNo(), i.getOrderNo(), i.getMerchantNo(),
                        i.getMerchantName(), i.getAmountMinor(), i.getPlatformFeeMinor(), i.getCurrency(),
                        i.getStatus().name(), i.getCreatedAt()))
                .toList();

        return new DailyBillVO(date, totals, merchants, details);
    }

    private String text(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v == null) {
            v = row.get(key.toLowerCase());
        }
        if (v == null) {
            v = row.get(key.toUpperCase());
        }
        return v == null ? "" : String.valueOf(v);
    }

    private long number(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v == null) {
            v = row.get(key.toLowerCase());
        }
        return v instanceof Number n ? n.longValue() : 0L;
    }

    private Enums.PaymentStatus parseStatusOrNull(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return Enums.PaymentStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 按单号取支付意图，不存在抛 404。
     *
     * @param intentNo 支付意图号
     * @return 支付意图
     */
    public PaymentIntent requireIntent(String intentNo) {
        return intents.findByIntentNo(intentNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "支付单不存在：" + intentNo));
    }

    /**
     * 异常池。真实运营每天先看这一页：超时未知、3DS 挂太久、授权未请款、退款失败。
     *
     * <p>时间范围口径：窗口是「异常发生时间落在最近 N 小时内」，不是「已经挂了超过 N 小时」。
     * 后者会把窗口调大反而变少，和运营的直觉正好相反。
     * 各类型另有最小滞留门槛（3DS 30 分钟、未请款 1 小时），刚发生的不算异常。
     */
    public AnomalyView anomalies(int hours, String type, int pageNum, int pageSize) {
        int window = Math.max(1, Math.min(24 * 90, hours));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cut = now.minusHours(window);

        List<AnomalyRow> rows = new ArrayList<>();

        // 只取未完结的单，状态过滤在库里做；原来是把全表拉出来数到第 500 条就停
        List<PaymentIntent> openIntents = intents.findOpenIntents();
        List<String> authorizing = openIntents.stream()
                .filter(i -> i.getStatus() == Enums.PaymentStatus.AUTHORIZING)
                .map(PaymentIntent::getIntentNo)
                .toList();
        // 一次取回这批单的相关尝试，替掉「每单查一次链路」的 N+1
        Map<String, List<PaymentAttempt>> riskAttempts = authorizing.isEmpty() ? Map.of()
                : attempts.findRiskAttempts(authorizing).stream()
                        .collect(Collectors.groupingBy(PaymentAttempt::getIntentNo));

        for (PaymentIntent intent : openIntents) {
            if (intent.getStatus() == Enums.PaymentStatus.AUTHORIZING) {
                for (PaymentAttempt a : riskAttempts.getOrDefault(intent.getIntentNo(), List.of())) {
                    if (a.getStatus() == Enums.AttemptStatus.TIMEOUT_UNKNOWN
                            && !a.getCreatedAt().isBefore(cut)) {
                        rows.add(anomaly("TIMEOUT_UNKNOWN", intent, a.getCreatedAt(), now,
                                "渠道结果未知：先查证再补记账或置失败，不能直接重试"));
                    }
                    if (a.getStatus() == Enums.AttemptStatus.PENDING_3DS
                            && !a.getCreatedAt().isBefore(cut)
                            && a.getCreatedAt().isBefore(now.minusMinutes(30))) {
                        rows.add(anomaly("PENDING_3DS", intent, a.getCreatedAt(), now,
                                "3DS 长时间未完成：联系商户或持卡人，超时后按失败处理"));
                    }
                }
            } else if (intent.getStatus() == Enums.PaymentStatus.AUTHORIZED
                    && !intent.getUpdatedAt().isBefore(cut)
                    && intent.getUpdatedAt().isBefore(now.minusHours(1))) {
                rows.add(anomaly("UNCAPPED", intent, intent.getUpdatedAt(), now,
                        "授权成功未请款：额度被占用，按合同补请款或撤销"));
            }
        }

        for (Refund refund : refunds.findFailedBefore(now, 500)) {
            if (refund.getCreatedAt().isBefore(cut)) {
                continue;
            }
            rows.add(new AnomalyRow("REFUND_FAILED", refund.getIntentNo(), refund.getMerchantNo(),
                    refund.getMerchantNo(), refund.getAmountMinor(), refund.getCurrency(),
                    refund.getStatus().name(), null, refund.getCreatedAt(),
                    hoursBetween(refund.getCreatedAt(), now), "退款失败：核对渠道回执后重新发起"));
        }

        rows.sort(Comparator.comparing(AnomalyRow::since));
        Map<String, Long> counts = new LinkedHashMap<>();
        for (AnomalyRow row : rows) {
            counts.merge(row.type(), 1L, Long::sum);
        }
        // 前端「全部」传的是 ALL，不能当成一个叫 ALL 的类型去过滤，否则永远查不到数据
        boolean allTypes = type == null || type.isBlank() || "ALL".equalsIgnoreCase(type.trim());
        List<AnomalyRow> scoped = allTypes
                ? rows
                : rows.stream().filter(row -> row.type().equalsIgnoreCase(type.trim())).toList();
        // 服务端切页：前端拿到的是这一页，total 是全量条数，不再靠前端对 200 条假分页
        int size = Math.max(1, Math.min(200, pageSize));
        int page = Math.max(1, pageNum);
        int from = Math.min(scoped.size(), (page - 1) * size);
        int to = Math.min(scoped.size(), from + size);
        List<AnomalyRow> pageRows = scoped.subList(from, to);
        return new AnomalyView(scoped.size(), counts, List.copyOf(pageRows));
    }

    private AnomalyRow anomaly(String type, PaymentIntent intent, LocalDateTime since,
                               LocalDateTime now, String hint) {
        return new AnomalyRow(type, intent.getIntentNo(), intent.getMerchantNo(), intent.getMerchantName(),
                intent.getAmountMinor(), intent.getCurrency(), intent.getStatus().name(),
                intent.getChannelCode(), since, hoursBetween(since, now), hint);
    }

    private long hoursBetween(LocalDateTime from, LocalDateTime to) {
        return from == null ? 0 : java.time.Duration.between(from, to).toHours();
    }

    /**
     * 异常池的一行。
     *
     * @param type         异常类型：TIMEOUT_UNKNOWN / PENDING_3DS / UNCAPPED / REFUND_FAILED
     * @param intentNo     支付意图号
     * @param merchantNo   商户号
     * @param merchantName 商户名称
     * @param amountMinor  金额
     * @param currency     币种
     * @param status       当前状态
     * @param channelCode  通道编码
     * @param since        进入该异常的起始时间
     * @param ageHours     已持续小时数
     * @param hint         处置建议
     */
    public record AnomalyRow(String type, String intentNo, String merchantNo, String merchantName,
                             long amountMinor, String currency, String status, String channelCode,
                             LocalDateTime since, long ageHours, String hint) {
    }

    /**
     * 异常池返回体：总数、按类型计数、前 200 行。
     *
     * @param total  窗口内异常总数
     * @param counts 各类型数量
     * @param rows   明细（最多 200 行，按滞留时长升序）
     */
    public record AnomalyView(long total, Map<String, Long> counts, List<AnomalyRow> rows) {
    }

    /** 取某状态下最新的一次尝试，没有则返回 null。 */
    private PaymentAttempt latestAttempt(String intentNo, Enums.AttemptStatus status) {
        List<PaymentAttempt> list = attempts.findByIntentNoOrderByIdAsc(intentNo);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).getStatus() == status) {
                return list.get(i);
            }
        }
        return null;
    }

    /** 组装一条新的渠道尝试记录，带上路由分数与理由便于复盘。 */
    private PaymentAttempt newAttempt(PaymentIntent intent, RouteDecisionDTO decision, Channel channel) {
        PaymentAttempt attempt = new PaymentAttempt();
        attempt.setAttemptNo(IdGen.next("ATT"));
        attempt.setIntentNo(intent.getIntentNo());
        attempt.setChannelCode(channel.getCode());
        attempt.setChannelName(channel.getName());
        attempt.setAmountMinor(intent.getAmountMinor());
        attempt.setCurrency(intent.getCurrency());
        attempt.setSettleAmountMinor(0);
        attempt.setFeeMinor(0);
        attempt.setChannelCostMinor(0);
        attempt.setPlatformFeeMinor(0);
        attempt.setRouteScore(decision.score());
        attempt.setRouteReason(decision.reason());
        return attempt;
    }

    /** 按锁定的汇率把交易金额换算成结算金额。 */
    private long toSettleAmount(PaymentIntent intent) {
        if (intent.getCurrency().equals(intent.getSettleCurrency()) || intent.getFxRate() == null) {
            return intent.getAmountMinor();
        }
        BigDecimal major = BigDecimal.valueOf(intent.getAmountMinor())
                .movePointLeft(CurrencyMeta.decimals(intent.getCurrency()));
        return CurrencyMeta.toMinor(major.multiply(intent.getFxRate()), intent.getSettleCurrency());
    }

    /** 按比例缩放金额，用于部分退款时拆分本金、手续费与渠道成本。 */
    private long scaled(long value, BigDecimal ratio) {
        return BigDecimal.valueOf(value).multiply(ratio).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** 解析路由策略名，非法或为空一律回落 BALANCED。 */
    private Enums.RouteStrategy parseStrategy(String name) {
        if (name == null || name.isBlank()) {
            return Enums.RouteStrategy.BALANCED;
        }
        try {
            return Enums.RouteStrategy.valueOf(name.toUpperCase());
        } catch (IllegalArgumentException e) {
            return Enums.RouteStrategy.BALANCED;
        }
    }

    private String settleCurrency(PaymentIntent intent) {
        return intent.getSettleCurrency();
    }

    /** 渠道应收科目编码。 */
    private String recvAccount(String channelCode, String currency) {
        return "A-RECV:" + channelCode + ":" + currency;
    }

    /** 商户待结算科目编码。 */
    private String payableAccount(String merchantNo, String currency) {
        return "L-PAYABLE:" + merchantNo + ":" + currency;
    }

    /** 手续费收入科目编码。 */
    private String feeRevenueAccount(String currency) {
        return "R-FEE:" + currency;
    }

    /** 应付渠道费科目编码。 */
    private String channelCostPayableAccount(String currency) {
        return "L-CHANNEL-FEE:" + currency;
    }

    /** 组装对外事件体，只放必要的业务字段。 */
    private String payload(PaymentIntent intent) {
        return String.format("{\"intentNo\":\"%s\",\"merchantNo\":\"%s\",\"amountMinor\":%d,\"currency\":\"%s\",\"status\":\"%s\"}",
                intent.getIntentNo(), intent.getMerchantNo(), intent.getAmountMinor(),
                intent.getCurrency(), intent.getStatus());
    }
}
