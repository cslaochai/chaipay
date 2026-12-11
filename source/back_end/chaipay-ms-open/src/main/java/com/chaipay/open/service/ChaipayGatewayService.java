package com.chaipay.open.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.open.client.ChaipayClient;
import com.chaipay.open.config.ChaipayProperties;
import com.chaipay.open.entity.ChaipayNotifyTask;
import com.chaipay.open.entity.ChaipayRefund;
import com.chaipay.open.entity.ChaipayTrade;
import com.chaipay.open.repository.ChaipayNotifyTaskRepository;
import com.chaipay.open.repository.ChaipayRefundRepository;
import com.chaipay.open.repository.ChaipayTradeRepository;
import com.chaipay.open.support.ChaipaySign;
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

    private final ChaipayProperties props;
    private final ChaipayTradeRepository trades;
    private final ChaipayRefundRepository refunds;
    private final ChaipayNotifyTaskRepository tasks;
    private final RestClient http = RestClient.create();

    public ChaipayGatewayService(ChaipayProperties props, ChaipayTradeRepository trades,
                                 ChaipayRefundRepository refunds, ChaipayNotifyTaskRepository tasks) {
        this.props = props;
        this.trades = trades;
        this.refunds = refunds;
        this.tasks = tasks;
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
