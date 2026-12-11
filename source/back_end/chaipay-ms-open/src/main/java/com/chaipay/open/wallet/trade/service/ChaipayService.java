package com.chaipay.open.wallet.trade.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.open.gateway.ChaipayClient;
import com.chaipay.open.gateway.ChaipayProperties;
import com.chaipay.open.wallet.trade.dto.ChaipayPrecreateDTO;
import com.chaipay.open.wallet.trade.entity.ChaipayTrade;
import com.chaipay.open.wallet.trade.repository.ChaipayTradeRepository;
import com.chaipay.open.gateway.ChaipaySign;
import com.chaipay.open.wallet.trade.vo.ChaipayTradeVO;
import com.chaipay.spi.PaymentProductPort.CreatePendingCommand;
import com.chaipay.spi.PaymentProductPort.IntentView;
import com.chaipay.spi.PaymentProductPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * chaipay 产品侧编排：建单、出码、查单、关单、退款、收通知。
 *
 * <p>依赖方向是 product -> core-spi，不 import 支付核心的任何类。钱怎么记账、状态机怎么走，
 * 全在 PaymentProductPort 背后；产品侧只负责协议和「等买家付款」这件事。
 */
@Service
public class ChaipayService {

    /** 专属通道编码，与 SeedData 里注册的一致 */
    public static final String CHANNEL_CODE = "CH_CHAIPAY";

    private static final Logger log = LoggerFactory.getLogger(ChaipayService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final PaymentProductPort payments;
    private final ChaipayClient client;
    private final ChaipayTradeRepository trades;
    private final ChaipayProperties props;

    public ChaipayService(PaymentProductPort payments, ChaipayClient client,
                          ChaipayTradeRepository trades, ChaipayProperties props) {
        this.payments = payments;
        this.client = client;
        this.trades = trades;
        this.props = props;
    }

    /**
     * 预下单：先在支付核心建「待买家付款」的单，再向 chaipay 要码。
     *
     * <p>顺序不能反：如果先要码再建单，网关侧已经有一笔待付交易，本地却因为建单失败什么都没有，
     * 患者付了钱就变成无主款。同一订单重复预下单直接复用原码，不再打网关。
     */
    public ChaipayTradeVO precreate(ChaipayPrecreateDTO req) {
        IntentView intent = payments.createPending(new CreatePendingCommand(
                req.merchantNo(), req.orderNo(), req.amountMinor(), req.currency().toUpperCase(),
                req.country(), CHANNEL_CODE, "CHAIPAY"));

        if ("FAILED".equals(intent.status())) {
            throw new BizException("预下单被风控拒绝：" + intent.intentNo());
        }

        ChaipayTrade existing = trades.findByOutTradeNo(intent.intentNo()).orElse(null);
        if (existing != null) {
            return view(existing, intent.status());
        }

        String totalAmount = ChaipaySign.toMajor(intent.amountMinor(), intent.currency());
        client.precreate(intent.intentNo(), totalAmount,
                intent.currency(), subject(req), req.merchantNo(), props.getNotifyUrl());

        // 交易单由网关侧落库（这是平台自己的账），产品侧只读它，不重复插一行 ——
        // 真实世界里这是两个库，本项目同一个库里就必须认一个主，否则同单会撞唯一键。
        ChaipayTrade trade = trades.findByOutTradeNo(intent.intentNo())
                .orElseThrow(() -> new BizException("chaipay 网关未返回交易单：" + intent.intentNo()));

        log.info("chaipay precreate intentNo={} tradeNo={} amount={} {}",
                 intent.intentNo(), trade.getTradeNo(), totalAmount, intent.currency());
        return view(trade, intent.status());
    }

    /**
     * 查单：本地状态只是缓存，网关状态才是事实。查到已付而本地未入账，这里直接补入账 ——
     * 通知会丢，但查单不会。
     */
    public ChaipayTradeVO query(String intentNo) {
        ChaipayTrade trade = requireTrade(intentNo);
        if (!trade.isApplied()) {
            Map<String, String> response = client.query(intentNo);
            if (Enums.ChaipayTradeStatus.TRADE_SUCCESS.name().equals(response.get("trade_status"))) {
                applyPaid(trade, response.get("total_amount"), response.get("buyer_id"), response.get("gmt_payment"));
            }
        }
        return view(trade, payments.view(intentNo).status());
    }

    /**
     * 关闭未支付交易。
     */
    public ChaipayTradeVO close(String intentNo) {
        ChaipayTrade trade = requireTrade(intentNo);
        if (trade.paid()) {
            throw new BizException(HttpStatus.CONFLICT, "交易已支付，不能关单，请走退款");
        }
        client.close(intentNo);
        trade.setStatus(Enums.ChaipayTradeStatus.TRADE_CLOSED);
        trade.setUpdatedAt(LocalDateTime.now());
        trades.save(trade);

        IntentView intent = payments.cancel(intentNo);
        return view(trade, intent.status());
    }

    /**
     * 退款：先让网关退（钱真的出去），再在本地冲账。
     * 反过来做就会出现「本地已退款、渠道没退」，账面上商户不欠钱，实际钱还在平台。
     */
    public ChaipayTradeVO refund(String intentNo, long amountMinor, String reason) {
        ChaipayTrade trade = requireTrade(intentNo);
        if (!trade.paid()) {
            throw new BizException(HttpStatus.CONFLICT, "交易未支付，不能退款");
        }
        String refundAmount = ChaipaySign.toMajor(amountMinor, trade.getCurrency());
        Map<String, String> response = client.refund(intentNo, refundAmount, IdGen.next("CPRF"));

        try {
            IntentView intent = payments.refund(intentNo, amountMinor, reason == null ? "chaipay 退款" : reason);
            trade.setRefundedAmountMinor(trade.getRefundedAmountMinor() + amountMinor);
            trade.setUpdatedAt(LocalDateTime.now());
            trades.save(trade);
            log.info("chaipay refund intentNo={} amount={} {} refund_no={}",
                     intentNo, refundAmount, trade.getCurrency(), response.get("trade_no"));
            return view(trade, intent.status());
        } catch (RuntimeException e) {
            // 渠道已退、本地失败：必须人工介入，不能静默吞掉
            log.error("chaipay 渠道退款成功但本地冲账失败，需人工核对 intentNo={} amount={} err={}",
                      intentNo, amountMinor, e.getMessage(), e);
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "渠道已退款，但本地冲账失败，已记录待人工核对：" + e.getMessage());
        }
    }

    /**
     * 异步通知：先验签，再判业务。返回裸文本 success 才算平台收到，其他内容平台会重试。
     */
    public String notify(Map<String, String> params) {
        if (!client.verifyNotify(params)) {
            log.warn("chaipay notify 验签失败 out_trade_no={}", params.get("out_trade_no"));
            return "failure";
        }
        String appId = params.get("app_id");
        if (appId == null || !appId.equals(props.getAppId())) {
            log.warn("chaipay notify app_id 不匹配：{}", appId);
            return "failure";
        }
        String outTradeNo = params.get("out_trade_no");
        ChaipayTrade trade = trades.findByOutTradeNo(outTradeNo).orElse(null);
        if (trade == null) {
            log.warn("chaipay notify 本地无此单：{}", outTradeNo);
            return "failure";
        }
        // 通知只认「已支付」，其它状态（关单、退款）不驱动本地入账
        if (!Enums.ChaipayTradeStatus.TRADE_SUCCESS.name().equals(params.get("trade_status"))) {
            return "success";
        }
        if (trade.isApplied()) {
            return "success";
        }
        try {
            applyPaid(trade, params.get("total_amount"), params.get("buyer_id"), params.get("gmt_payment"));
            return "success";
        } catch (Exception e) {
            log.error("chaipay notify 入账失败 out_trade_no={} err={}", outTradeNo, e.getMessage(), e);
            return "failure";
        }
    }

    /**
     * 最近若干笔网关交易。
     */
    public List<ChaipayTradeVO> list(int limit) {
        return trades.findAllByOrderByIdDesc().stream()
                .limit(Math.max(1, Math.min(200, limit)))
                .map(t -> view(t, safeIntentStatus(t.getOutTradeNo())))
                .toList();
    }

    /**
     * 交易详情。
     */
    public ChaipayTradeVO detail(String intentNo) {
        return view(requireTrade(intentNo), safeIntentStatus(intentNo));
    }

    /**
     * 生成指定日期的对账单，按交易逐行汇总。
     */
    public String bill(LocalDate date) {
        return client.bill(date);
    }

    /**
     * 入账：金额以本地建单为准，网关金额只用于比对；confirmPaid 会逐分校验。
     */
    private void applyPaid(ChaipayTrade trade, String totalAmount, String buyerId, String gmtPayment) {
        String currency = trade.getCurrency();
        long paidMinor = totalAmount == null || totalAmount.isBlank()
                ? trade.getAmountMinor() : ChaipaySign.toMinor(totalAmount, currency);

        payments.confirmPaid(trade.getOutTradeNo(), trade.getTradeNo(), paidMinor);

        trade.setStatus(Enums.ChaipayTradeStatus.TRADE_SUCCESS);
        trade.setBuyerId(buyerId == null || buyerId.isBlank() ? "2088default" : buyerId);
        trade.setPaidAt(gmtPayment == null || gmtPayment.isBlank()
                ? LocalDateTime.now() : LocalDateTime.parse(gmtPayment, TS));
        trade.setApplied(Boolean.TRUE);
        trade.setUpdatedAt(LocalDateTime.now());
        trades.save(trade);
    }

    private ChaipayTrade requireTrade(String intentNo) {
        return trades.findByOutTradeNo(intentNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "chaipay 交易不存在：" + intentNo));
    }

    private String safeIntentStatus(String intentNo) {
        try {
            return payments.view(intentNo).status();
        } catch (BizException e) {
            return "UNKNOWN";
        }
    }

    private String subject(ChaipayPrecreateDTO req) {
        return req.subject() == null || req.subject().isBlank() ? "chaipay order " + req.orderNo() : req.subject();
    }

    private ChaipayTradeVO view(ChaipayTrade trade, String intentStatus) {
        return new ChaipayTradeVO(trade.getOutTradeNo(), trade.getTradeNo(), trade.getStatus().name(),
                trade.getAmountMinor(), trade.getRefundedAmountMinor(), trade.getCurrency(),
                trade.getQrCode(), props.getCashierUrl() + "?trade_no=" + trade.getTradeNo(),
                intentStatus, trade.getBuyerId(), trade.getPaidAt(), trade.getCreatedAt());
    }
}
