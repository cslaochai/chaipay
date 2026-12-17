package com.chaipay.open.gateway;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.open.wallet.trade.entity.ChaipayNotifyTask;
import com.chaipay.open.wallet.trade.entity.ChaipayRefund;
import com.chaipay.open.wallet.trade.entity.ChaipayTrade;
import com.chaipay.open.wallet.trade.repository.ChaipayNotifyTaskRepository;
import com.chaipay.open.wallet.trade.repository.ChaipayRefundRepository;
import com.chaipay.open.wallet.trade.repository.ChaipayTradeRepository;
import com.chaipay.spi.PaymentProductPort;
import com.chaipay.spi.PaymentProductPort.CreatePendingCommand;
import com.chaipay.spi.PaymentProductPort.IntentView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * chaipay 网关（平台侧）的模拟实现。
 *
 * <p>它不是「返回一个假的成功」，而是把平台该做的事真做了一遍：验签、落交易、状态流转、
 * 生成二维码、异步通知带重试、出对账单。商户侧（ChaipayClient）走 HTTP 调它，
 * 所以整条链路跟接真实开放平台没有区别，只是把公网换成了 localhost。
 */
@Service
public class ChaipayGatewayService {

    private static final Logger log = LoggerFactory.getLogger(ChaipayGatewayService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter TRADE_NO_TS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 网关直连收单落支付核心时使用的专属通道，与产品侧 ChaipayService 保持一致 */
    private static final String CORE_CHANNEL_CODE = "CH_CHAIPAY";

    private final ChaipayProperties props;
    private final ChaipayTradeRepository trades;
    private final ChaipayRefundRepository refunds;
    private final ChaipayNotifyTaskRepository tasks;
    private final PaymentProductPort payments;
    private final RestClient http = RestClient.create();

    public ChaipayGatewayService(ChaipayProperties props, ChaipayTradeRepository trades,
                                 ChaipayRefundRepository refunds, ChaipayNotifyTaskRepository tasks,
                                 PaymentProductPort payments) {
        this.props = props;
        this.trades = trades;
        this.refunds = refunds;
        this.tasks = tasks;
        this.payments = payments;
    }

    // ---------------------------------------------------------------- 交易

    /**
     * 当面付预下单。同一个 out_trade_no 重复调用返回同一张码：商户重试不该产生第二笔待付交易。
     */
    public Map<String, String> precreate(Map<String, String> params) {
        requireApp(params);
        verifyAppSign(params);

        String outTradeNo = required(params, "out_trade_no");
        String totalAmount = required(params, "total_amount");
        String currency = params.getOrDefault("currency", "CNY").toUpperCase();
        String subject = params.getOrDefault("subject", "chaipay order");
        long amountMinor = ChaipaySign.toMinor(totalAmount, currency);

        ChaipayTrade existing = trades.findByOutTradeNo(outTradeNo).orElse(null);
        if (existing != null) {
            return ok(Map.of(
                    "out_trade_no", existing.getOutTradeNo(),
                    "trade_no", existing.getTradeNo(),
                    "qr_code", existing.getQrCode(),
                    "trade_status", existing.getStatus().name()));
        }

        ChaipayTrade trade = new ChaipayTrade();
        trade.setAppId(params.get("app_id"));
        trade.setOutTradeNo(outTradeNo);
        trade.setTradeNo(nextTradeNo());
        trade.setMerchantNo(params.getOrDefault("merchant_no", "UNKNOWN"));
        trade.setSubject(subject);
        trade.setAmountMinor(amountMinor);
        trade.setCurrency(currency);
        trade.setNotifyUrl(params.getOrDefault("notify_url", props.getNotifyUrl()));
        trade.setStatus(Enums.ChaipayTradeStatus.WAIT_BUYER_PAY);
        trade.setQrCode(props.getCashierUrl() + "?trade_no=" + trade.getTradeNo());
        bridgePending(trade);
        trades.save(trade);

        log.info("chaipay precreate outTradeNo={} tradeNo={} amount={} {}",
                 outTradeNo, trade.getTradeNo(), totalAmount, currency);

        return ok(Map.of(
                "out_trade_no", trade.getOutTradeNo(),
                "trade_no", trade.getTradeNo(),
                "qr_code", trade.getQrCode(),
                "trade_status", trade.getStatus().name()));
    }

    /**
     * 网关查单：按商户订单号返回交易状态与金额。
     */
    public Map<String, String> query(Map<String, String> params) {
        requireApp(params);
        verifyAppSign(params);
        ChaipayTrade trade = findTrade(params.get("out_trade_no"), params.get("trade_no"));
        return ok(tradeFields(trade));
    }

    /**
     * 关单。只有「等买家付款」能关；已经付过的单关不掉，只能退款 —— 这条规则和支付宝一致。
     */
    public Map<String, String> close(Map<String, String> params) {
        requireApp(params);
        verifyAppSign(params);
        ChaipayTrade trade = findTrade(params.get("out_trade_no"), params.get("trade_no"));
        if (trade.paid()) {
            throw new BizException(HttpStatus.CONFLICT, "交易已支付，不能关单，请走退款：" + trade.getTradeNo());
        }
        if (trade.getStatus() != Enums.ChaipayTradeStatus.TRADE_CLOSED) {
            trade.setStatus(Enums.ChaipayTradeStatus.TRADE_CLOSED);
            trade.setUpdatedAt(LocalDateTime.now());
            trades.save(trade);
        }
        return ok(Map.of("out_trade_no", trade.getOutTradeNo(), "trade_no", trade.getTradeNo(),
                "trade_status", trade.getStatus().name()));
    }

    /**
     * 退款（同步返回）。退多少、还能退多少由平台判，商户侧不能凭自己记的账就退。
     *
     * <p>幂等按 out_refund_no：商户重试同一笔退费，拿回的是上一次的结果，
     * 不会再退一次钱（只靠「累计已退金额」是判不出来的，部分退款时尤其明显）。
     */
    public Map<String, String> refund(Map<String, String> params) {
        requireApp(params);
        verifyAppSign(params);
        ChaipayTrade trade = findTrade(params.get("out_trade_no"), params.get("trade_no"));
        String outRefundNo = required(params, "out_refund_no");

        ChaipayRefund existing = refunds.findByOutRefundNo(outRefundNo).orElse(null);
        if (existing != null) {
            if (!trade.getTradeNo().equals(existing.getTradeNo())) {
                throw new BizException(HttpStatus.CONFLICT,
                        "退费单号已被另一笔交易使用：" + outRefundNo + "（" + existing.getTradeNo() + "）");
            }
            return refundResult(trade, existing, existing.getAmountMinor());
        }

        String refundAmount = required(params, "refund_amount");
        long refundMinor = ChaipaySign.toMinor(refundAmount, trade.getCurrency());

        if (!trade.paid()) {
            throw new BizException(HttpStatus.CONFLICT, "交易未支付，不能退款：" + trade.getTradeNo());
        }
        if (refundMinor <= 0 || refundMinor > trade.refundableMinor()) {
            throw new BizException(HttpStatus.CONFLICT,
                    "退款金额非法：可退 " + ChaipaySign.toMajor(trade.refundableMinor(), trade.getCurrency())
                            + " " + trade.getCurrency());
        }

        ChaipayRefund refund = new ChaipayRefund();
        refund.setTradeNo(trade.getTradeNo());
        refund.setOutTradeNo(trade.getOutTradeNo());
        refund.setOutRefundNo(outRefundNo);
        refund.setRefundNo(nextRefundNo());
        refund.setAmountMinor(refundMinor);
        refund.setCurrency(trade.getCurrency());
        refund.setReason(params.getOrDefault("refund_reason", ""));
        refunds.save(refund);

        trade.setRefundedAmountMinor(trade.getRefundedAmountMinor() + refundMinor);
        trade.setUpdatedAt(LocalDateTime.now());
        trades.save(trade);

        log.info("chaipay refund tradeNo={} outRefundNo={} refund={} {} totalRefunded={}",
                 trade.getTradeNo(), outRefundNo, refundAmount, trade.getCurrency(), trade.getRefundedAmountMinor());

        return refundResult(trade, refund, refundMinor);
    }

    /**
     * 退款应答：首次退款与幂等重试回同一份字段，商户侧不需要为「是不是重试」写分支。
     */
    private Map<String, String> refundResult(ChaipayTrade trade, ChaipayRefund refund, long refundMinor) {
        return ok(Map.of(
                "out_trade_no", trade.getOutTradeNo(),
                "trade_no", trade.getTradeNo(),
                "out_refund_no", refund.getOutRefundNo(),
                "refund_no", refund.getRefundNo(),
                "refund_fee", ChaipaySign.toMajor(refundMinor, trade.getCurrency()),
                "refund_status", refund.getStatus().name(),
                "gmt_refund", refund.getCreatedAt().format(TS)));
    }

    /**
     * 模拟买家扫码付款（收银台按钮）。真实环境这一步发生在买家钱包里，
     * 这里把它做成一个公开端点，方便演示「付完款平台主动回调」。
     */
    public Map<String, String> fastpay(String tradeNo, String buyerId) {
        ChaipayTrade trade = trades.findByTradeNo(tradeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "交易不存在：" + tradeNo));
        return markPaid(trade, buyerId);
    }

    /**
     * 同一动作按商户订单号发起：外部系统（HIS 收费台、仿真引擎）只持有自己下单时的
     * out_trade_no，拿不到平台交易号，付款只能靠这一跳对齐。
     */
    public Map<String, String> fastpayByOutTradeNo(String outTradeNo, String buyerId) {
        ChaipayTrade trade = trades.findByOutTradeNo(outTradeNo == null ? "" : outTradeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "交易不存在：" + outTradeNo));
        return markPaid(trade, buyerId);
    }

    private Map<String, String> markPaid(ChaipayTrade trade, String buyerId) {
        if (trade.paid()) {
            return ok(Map.of("trade_no", trade.getTradeNo(), "trade_status", trade.getStatus().name(),
                    "msg", "交易已支付，重复付款被忽略"));
        }
        if (trade.getStatus() == Enums.ChaipayTradeStatus.TRADE_CLOSED) {
            throw new BizException(HttpStatus.CONFLICT, "交易已关闭，不能再付：" + trade.getTradeNo());
        }

        // 先让支付核心记账（建待付单 → 确认到账写分录），成功后再对外宣布已付，
        // 否则会出现网关已付、平台账上却没有这笔钱的断头账。
        bridgePaid(trade);

        trade.setStatus(Enums.ChaipayTradeStatus.TRADE_SUCCESS);
        trade.setBuyerId(buyerId == null || buyerId.isBlank() ? "2088default" : buyerId);
        trade.setPaidAt(LocalDateTime.now());
        trade.setUpdatedAt(LocalDateTime.now());
        trades.save(trade);

        enqueueNotify(trade);
        log.info("chaipay fastpay tradeNo={} amount={} {}", trade.getTradeNo(),
                ChaipaySign.toMajor(trade.getAmountMinor(), trade.getCurrency()), trade.getCurrency());
        return ok(Map.of("trade_no", trade.getTradeNo(), "trade_status", trade.getStatus().name(),
                "gmt_payment", trade.getPaidAt().format(TS)));
    }

    /**
     * 对账单：按支付日期出 CSV。真实平台是日终文件，这里同样只出「那一天付成功的交易」，
     * 这样对账差异才可能是真的差异（短款、金额不符），而不是拿一份空账单去比。
     *
     * <p>当天发生的退款另出一行（金额为负、退款单号作流水号）：商户的退款流水记的就是退款单号，
     * 合成在收款行的 refunded 列里，商户那边按号勾对就永远勾不上，只能靠金额猜。
     */
    public String bill(LocalDate billDate) {
        LocalDateTime from = billDate.atStartOfDay();
        LocalDateTime to = billDate.plusDays(1).atStartOfDay();
        StringBuilder sb = new StringBuilder("trade_no,out_trade_no,amount,currency,status,gmt_payment,refunded\n");
        List<ChaipayTrade> list = trades.findByPaidAtBetween(from, to);
        for (ChaipayTrade t : list) {
            sb.append(t.getTradeNo()).append(',')
                    .append(t.getOutTradeNo()).append(',')
                    .append(ChaipaySign.toMajor(t.getAmountMinor(), t.getCurrency())).append(',')
                    .append(t.getCurrency()).append(',')
                    .append(t.getStatus()).append(',')
                    .append(t.getPaidAt() == null ? "" : t.getPaidAt().format(TS)).append(',')
                    .append(ChaipaySign.toMajor(t.getRefundedAmountMinor(), t.getCurrency())).append('\n');
        }
        for (ChaipayRefund r : refunds.findByCreatedAtBetween(from, to)) {
            sb.append(r.getRefundNo()).append(',')
                    .append(r.getOutTradeNo()).append(',')
                    .append('-' + ChaipaySign.toMajor(r.getAmountMinor(), r.getCurrency())).append(',')
                    .append(r.getCurrency()).append(',')
                    .append(r.getStatus()).append(',')
                    .append(r.getCreatedAt().format(TS)).append(',')
                    .append("0.00").append('\n');
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- 支付核心桥接

    /**
     * 网关直连单（如 HIS 收费台）在下单时就落一笔支付核心待付单，
     * 这样买家付款后才有 attempt 可确认、有分录可记、进得了清算批和银行备付金户。
     *
     * <p>产品侧走 /api/chaipay/precreate 时会先建核心单，再回头调网关本方法，
     * 此时 out_trade_no 本身就是核心单号，查得到单据，直接跳过，不能重复建单。
     */
    private void bridgePending(ChaipayTrade trade) {
        if (!bridgeable(trade) || findIntent(trade.getOutTradeNo()) != null) {
            return;
        }
        IntentView intent = createPendingQuietly(trade);
        if (intent == null) {
            return;
        }
        if ("FAILED".equals(intent.status())) {
            throw new BizException(HttpStatus.BAD_REQUEST, "支付核心风控拒绝：" + intent.intentNo());
        }
        log.info("chaipay 网关建单向支付核心桥接 outTradeNo={} intentNo={} status={}",
                trade.getOutTradeNo(), intent.intentNo(), intent.status());
    }

    /**
     * 买家付款后把网关交易推进支付核心：建待付单（幂等复用）→ 确认到账。
     * 确认到账会走与卡支付完全一致的 settleSuccess，写 ledger_entry 并把 attempt 置为待清算，
     * 后续由 /api/settlements/run 纳入清算批、净额贷记 chai_bank 备付金户。
     *
     * <p>同样要避开产品侧的单：out_trade_no 就是核心单号（CP…）时，产品侧回调会自己 confirmPaid，
     * 这里跳过，避免一笔收款记两次账。
     */
    private void bridgePaid(ChaipayTrade trade) {
        if (!bridgeable(trade) || findIntent(trade.getOutTradeNo()) != null) {
            return;
        }
        IntentView intent = createPendingQuietly(trade);
        if (intent == null) {
            return;
        }
        String status = intent.status();
        if ("FAILED".equals(status)) {
            throw new BizException(HttpStatus.CONFLICT, "支付核心建单被风控拒绝，不能确认收款：" + intent.intentNo());
        }
        if ("CAPTURED".equals(status) || "PARTIALLY_REFUNDED".equals(status) || "REFUNDED".equals(status)) {
            return;
        }
        IntentView paid = payments.confirmPaid(intent.intentNo(), trade.getTradeNo(), trade.getAmountMinor());
        log.info("chaipay 网关付款入支付核心 outTradeNo={} intentNo={} status={} amount={} {}",
                trade.getOutTradeNo(), paid.intentNo(), paid.status(), trade.getAmountMinor(), trade.getCurrency());
    }

    /** 商户号有效且不是产品侧已建单（out_trade_no 查不到核心单）才需要桥接 */
    private boolean bridgeable(ChaipayTrade trade) {
        String merchantNo = trade.getMerchantNo();
        return merchantNo != null && !merchantNo.isBlank() && !"UNKNOWN".equals(merchantNo);
    }

    /** 按核心单号查单：查不到（非产品侧单）返回 null，其它异常照常抛出 */
    private IntentView findIntent(String intentNo) {
        try {
            return payments.view(intentNo);
        } catch (BizException e) {
            return null;
        }
    }

    /** 幂等建待付单；商户已停用/不存在时保持网关老行为（仅落网关交易），不阻断开放平台联调 */
    private IntentView createPendingQuietly(ChaipayTrade trade) {
        try {
            return payments.createPending(new CreatePendingCommand(
                    trade.getMerchantNo(), trade.getOutTradeNo(), trade.getAmountMinor(), trade.getCurrency(),
                    null, CORE_CHANNEL_CODE, "CHAIPAY"));
        } catch (BizException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (msg.contains("商户不存在") || msg.contains("商户当前状态不可收款")) {
                log.warn("chaipay 网关交易未桥接支付核心（{}） merchantNo={} outTradeNo={}",
                        msg, trade.getMerchantNo(), trade.getOutTradeNo());
                return null;
            }
            throw e;
        }
    }

    // ---------------------------------------------------------------- 通知

    private void enqueueNotify(ChaipayTrade trade) {
        ChaipayNotifyTask task = new ChaipayNotifyTask();
        task.setTradeNo(trade.getTradeNo());
        task.setState(Enums.ChaipayNotifyStatus.PENDING);
        task.setPayload(notifyBody(trade));
        task.setNextRetryAt(LocalDateTime.now());
        tasks.save(task);
    }

    /**
     * 通知报文：平台私钥签名。商户侧验签通过才会入账，验不过就当没收到。
     */
    private String notifyBody(ChaipayTrade trade) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("app_id", trade.getAppId());
        body.put("out_trade_no", trade.getOutTradeNo());
        body.put("trade_no", trade.getTradeNo());
        body.put("trade_status", trade.getStatus().name());
        body.put("total_amount", ChaipaySign.toMajor(trade.getAmountMinor(), trade.getCurrency()));
        body.put("currency", trade.getCurrency());
        body.put("buyer_id", trade.getBuyerId());
        body.put("gmt_payment", trade.getPaidAt() == null ? "" : trade.getPaidAt().format(TS));
        body.put("notify_time", LocalDateTime.now().format(TS));
        body.put("sign_type", "RSA2");
        body.put("sign", ChaipaySign.sign(body, props.getPlatformPrivateKey()));
        StringBuilder sb = new StringBuilder();
        body.forEach((k, v) -> {
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(k).append('=').append(v == null ? "" : v);
        });
        return sb.toString();
    }

    /**
     * 通知投递。成功条件是商户回裸文本 success；失败按 2s、4s、8s 退避重试。
     */
    @Scheduled(fixedDelay = 2000)
    public void dispatchNotifications() {
        List<ChaipayNotifyTask> pending = tasks.findByStateOrderByNextRetryAtAsc(Enums.ChaipayNotifyStatus.PENDING);
        LocalDateTime now = LocalDateTime.now();
        for (ChaipayNotifyTask task : pending) {
            if (task.getNextRetryAt().isAfter(now)) {
                continue;
            }
            deliver(task);
        }
    }

    private void deliver(ChaipayNotifyTask task) {
        ChaipayTrade trade = trades.findByTradeNo(task.getTradeNo()).orElse(null);
        if (trade == null || task.getPayload() == null) {
            task.setState(Enums.ChaipayNotifyStatus.FAILED);
            task.setLastResponse("交易不存在");
            tasks.save(task);
            return;
        }
        String url = trade.getNotifyUrl() == null || trade.getNotifyUrl().isBlank()
                ? props.getNotifyUrl() : trade.getNotifyUrl();
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            for (String pair : task.getPayload().split("&")) {
                int idx = pair.indexOf('=');
                if (idx > 0) {
                    form.add(pair.substring(0, idx), pair.substring(idx + 1));
                }
            }
            String response = http.post().uri(url)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
            task.setAttempt(task.getAttempt() + 1);
            task.setLastResponse(truncate(response));
            if (response != null && response.trim().equalsIgnoreCase("success")) {
                task.setState(Enums.ChaipayNotifyStatus.SUCCESS);
            } else {
                retryLater(task);
            }
            tasks.save(task);
        } catch (Exception e) {
            task.setAttempt(task.getAttempt() + 1);
            task.setLastResponse(truncate(e.getMessage()));
            retryLater(task);
            tasks.save(task);
            log.warn("chaipay notify failed tradeNo={} attempt={} err={}", task.getTradeNo(), task.getAttempt(), e.getMessage());
        }
    }

    private void retryLater(ChaipayNotifyTask task) {
        if (task.getAttempt() >= props.getNotifyMaxRetry()) {
            task.setState(Enums.ChaipayNotifyStatus.FAILED);
            return;
        }
        task.setNextRetryAt(LocalDateTime.now().plusSeconds((long) Math.pow(2, task.getAttempt())));
    }

    // ---------------------------------------------------------------- 工具

    private Map<String, String> tradeFields(ChaipayTrade trade) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("out_trade_no", trade.getOutTradeNo());
        m.put("trade_no", trade.getTradeNo());
        m.put("trade_status", trade.getStatus().name());
        m.put("total_amount", ChaipaySign.toMajor(trade.getAmountMinor(), trade.getCurrency()));
        m.put("currency", trade.getCurrency());
        m.put("buyer_id", trade.getBuyerId() == null ? "" : trade.getBuyerId());
        m.put("gmt_payment", trade.getPaidAt() == null ? "" : trade.getPaidAt().format(TS));
        return m;
    }

    private ChaipayTrade findTrade(String outTradeNo, String tradeNo) {
        if (outTradeNo != null && !outTradeNo.isBlank()) {
            return trades.findByOutTradeNo(outTradeNo)
                    .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "交易不存在：" + outTradeNo));
        }
        if (tradeNo != null && !tradeNo.isBlank()) {
            return trades.findByTradeNo(tradeNo)
                    .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "交易不存在：" + tradeNo));
        }
        throw new BizException("out_trade_no 与 trade_no 不能同时为空");
    }

    private void requireApp(Map<String, String> params) {
        String appId = params.get("app_id");
        if (appId == null || !appId.equals(props.getAppId())) {
            throw new BizException(HttpStatus.UNAUTHORIZED, "app_id 未开通或不存在：" + appId);
        }
    }

    private void verifyAppSign(Map<String, String> params) {
        if (!ChaipaySign.verify(params, props.getAppPublicKey())) {
            throw new BizException(HttpStatus.UNAUTHORIZED, "验签失败：请求不是该应用发出或被篡改");
        }
    }

    private String required(Map<String, String> params, String key) {
        String value = params.get(key);
        if (value == null || value.isBlank()) {
            throw new BizException(key + " 不能为空");
        }
        return value;
    }

    private String nextTradeNo() {
        return "CP" + LocalDateTime.now().format(TRADE_NO_TS)
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    private String nextRefundNo() {
        return "CPR" + LocalDateTime.now().format(TRADE_NO_TS)
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    private Map<String, String> ok(Map<String, String> data) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("code", "10000");
        m.put("msg", "Success");
        m.putAll(data);
        m.put("sign_type", "RSA2");
        m.put("sign", ChaipaySign.sign(m, props.getPlatformPrivateKey()));
        return m;
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 400 ? text : text.substring(0, 400);
    }
}
