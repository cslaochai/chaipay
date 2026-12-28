package com.chaipay.fx.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.fx.entity.FxDeal;
import com.chaipay.fx.entity.FxGainLoss;
import com.chaipay.fx.entity.FxPosition;
import com.chaipay.fx.entity.FxQuote;
import com.chaipay.fx.repository.FxDealRepository;
import com.chaipay.fx.repository.FxGainLossRepository;
import com.chaipay.fx.repository.FxPositionRepository;
import com.chaipay.fx.repository.FxQuoteRepository;
import com.chaipay.ledger.dto.PostingDTO;
import com.chaipay.ledger.service.LedgerAccounts;
import com.chaipay.ledger.service.LedgerService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 换汇成交与交割。
 *
 * <p>报价只是「价格锁 15 分钟」，成交才产生买卖义务，交割才动钱。三步分开的原因：
 * 成交当天客户可能改单，交割日资金才真正划付，中间这段就是外汇交易里的「起息日差」。
 *
 * <p>交割记账分两笔，因为借贷必须同币种：
 * <ol>
 *   <li>卖币种一侧：借记商户存款（减少）、贷记平台现金（增加），金额相等；</li>
 *   <li>买币种一侧：按中间价借记平台现金、按客户价贷记商户存款，差额贷记汇兑收益。</li>
 * </ol>
 * 两笔各自平衡，合起来才是完整的换汇。点差收益不是另算的，它就长在第二笔的差额里。
 */
@Service
public class FxDealService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 成交默认 T+1 起息，与银行结售汇的即期交割习惯一致 */
    private static final int VALUE_DATE_DAYS = 1;

    private final FxQuoteRepository quotes;
    private final FxDealRepository deals;
    private final FxPositionRepository positions;
    private final FxGainLossRepository gainLosses;
    private final FxService fxService;
    private final LedgerService ledger;
    private final FxTraceService fxTrace;

    public FxDealService(FxQuoteRepository quotes, FxDealRepository deals, FxPositionRepository positions,
                         FxGainLossRepository gainLosses, FxService fxService, LedgerService ledger,
                         FxTraceService fxTrace) {
        this.quotes = quotes;
        this.deals = deals;
        this.positions = positions;
        this.gainLosses = gainLosses;
        this.fxService = fxService;
        this.ledger = ledger;
        this.fxTrace = fxTrace;
    }

    /**
     * 按锁汇报价成交：锁定汇率与金额，生成待交割的成交单。
     *
     * <p>同一张报价重复提交返回原成交单，不重复成交——报价是一次性凭证。
     *
     * @param quoteNo     报价单号
     * @param amountMinor 卖出金额，最小单位
     * @param dealType    成交类型，空按结汇
     * @return 成交单
     */
    @Transactional
    public FxDeal deal(String quoteNo, long amountMinor, Enums.FxDealType dealType) {
        if (amountMinor <= 0) {
            throw new BizException("成交金额必须大于 0");
        }
        FxQuote quote = quotes.findByQuoteNo(quoteNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "报价单不存在：" + quoteNo));
        FxDeal existing = deals.findByQuoteNo(quoteNo).orElse(null);
        if (existing != null) {
            return existing;
        }
        if (quote.getStatus() != Enums.FxQuoteStatus.ACTIVE) {
            throw new BizException(HttpStatus.CONFLICT, "报价单已成交或已失效：" + quoteNo);
        }
        fxService.requireActive(quoteNo);

        LocalDate today = LocalDate.now();
        FxDeal deal = new FxDeal();
        deal.setDealNo(IdGen.next("FXD"));
        deal.setDealType(dealType == null ? Enums.FxDealType.SETTLE : dealType);
        deal.setBaseCurrency(quote.getBaseCurrency());
        deal.setQuoteCurrency(quote.getQuoteCurrency());
        deal.setAmountMinor(amountMinor);
        deal.setRate(quote.getClientRate());
        deal.setConvertedMinor(fxService.convert(amountMinor, quote.getBaseCurrency(), quote));
        deal.setQuoteNo(quoteNo);
        deal.setDealDate(today);
        deal.setValueDate(today.plusDays(VALUE_DATE_DAYS));
        deal.setStatus(Enums.FxDealStatus.PENDING);
        FxDeal saved = deals.save(deal);

        // 成交分摊：把成交挂到该报价用过的业务单上，供换汇回溯反查
        fxTrace.allocateTradeForQuote(saved.getDealNo(), quoteNo);

        quote.setStatus(Enums.FxQuoteStatus.USED);
        quotes.save(quote);
        return saved;
    }

    /**
     * 交割：按成交价划付两币种资金，记复式账、动头寸、确认汇兑损益。
     *
     * @param dealNo 成交号
     * @return 交割后的成交单
     */
    @Transactional
    public FxDeal settle(String dealNo) {
        FxDeal deal = deals.findByDealNo(dealNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "成交单不存在：" + dealNo));
        if (deal.getStatus() == Enums.FxDealStatus.SUCCESS) {
            return deal;
        }
        if (deal.getStatus() != Enums.FxDealStatus.PENDING) {
            throw new BizException(HttpStatus.CONFLICT, "当前状态不可交割：" + deal.getStatus());
        }
        FxQuote quote = quotes.findByQuoteNo(deal.getQuoteNo())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "成交单关联的报价不存在"));

        long soldMinor = deal.getAmountMinor();
        long boughtMinor = deal.getConvertedMinor();
        long boughtAtMid = fxService.convertAtMid(soldMinor, deal.getBaseCurrency(), quote);
        long spreadMinor = boughtAtMid - boughtMinor;
        if (spreadMinor < 0) {
            throw new BizException("成交价高于中间价，点差为负，请检查报价：" + deal.getDealNo());
        }

        String merchantNo = quote.getMerchantNo();
        String base = deal.getBaseCurrency();
        String quoteCcy = deal.getQuoteCurrency();

        // 卖币种一侧：商户存款减少，平台现金增加
        ledger.post(Enums.LedgerBizType.FX_CONVERSION, deal.getDealNo(), List.of(
                PostingDTO.debit(LedgerAccounts.merchantPayable(merchantNo, base), "商户待结算-" + base,
                        Enums.AccountType.LIABILITY, soldMinor, base),
                PostingDTO.credit(LedgerAccounts.platformCash(base), "平台备付金-" + base,
                        Enums.AccountType.ASSET, soldMinor, base)));

        // 买币种一侧：平台按中间价付出，商户按客户价收到，差额是点差收益
        List<PostingDTO> buyLeg = new ArrayList<>();
        buyLeg.add(PostingDTO.debit(LedgerAccounts.platformCash(quoteCcy), "平台备付金-" + quoteCcy,
                Enums.AccountType.ASSET, boughtAtMid, quoteCcy));
        buyLeg.add(PostingDTO.credit(LedgerAccounts.merchantPayable(merchantNo, quoteCcy), "商户待结算-" + quoteCcy,
                Enums.AccountType.LIABILITY, boughtMinor, quoteCcy));
        if (spreadMinor > 0) {
            buyLeg.add(PostingDTO.credit(LedgerAccounts.fxSpreadRevenue(quoteCcy), "汇兑点差收益-" + quoteCcy,
                    Enums.AccountType.REVENUE, spreadMinor, quoteCcy));
        }
        String voucherNo = ledger.post(Enums.LedgerBizType.FX_CONVERSION, deal.getDealNo(), buyLeg);

        // 卖出 base 形成空头，买入 quote 形成多头，净头寸即敞口
        movePosition(base, 0, soldMinor);
        movePosition(quoteCcy, boughtMinor, 0);

        LocalDate today = LocalDate.now();
        FxGainLoss gl = new FxGainLoss();
        gl.setGlNo(IdGen.next("FXG"));
        gl.setBizDate(today);
        gl.setCurrency(quoteCcy);
        gl.setGainMinor(spreadMinor);
        gl.setLossMinor(0);
        gl.setNetMinor(spreadMinor);
        gl.setVoucherNo(voucherNo);
        gainLosses.save(gl);

        deal.setStatus(Enums.FxDealStatus.SUCCESS);
        deal.setVoucherNo(voucherNo);
        deal.setBankRef(IdGen.next("FXB"));
        return deals.save(deal);
    }

    /** 最近成交，倒序。 */
    public List<FxDeal> recent(int limit) {
        return deals.findRecent(limit);
    }

    /** 当日头寸，按币种。 */
    public List<FxPosition> positionsToday() {
        return positions.findByDate(LocalDate.now());
    }

    /** 最近汇兑损益。 */
    public List<FxGainLoss> gainLosses(int limit) {
        return gainLosses.findRecent(limit);
    }

    /**
     * 头寸增减：net = 多头 - 空头。传入正数记多头，负数记空头，净头寸随之变动。
     */
    private void movePosition(String currency, long longDelta, long shortDelta) {
        LocalDate today = LocalDate.now();
        FxPosition position = positions.findByCurrencyAndDate(currency, today).orElseGet(() -> {
            FxPosition fresh = new FxPosition();
            fresh.setPositionNo("FXP" + today.format(DAY) + currency);
            fresh.setCurrency(currency);
            fresh.setPositionDate(today);
            return fresh;
        });
        position.setLongMinor(position.getLongMinor() + longDelta);
        position.setShortMinor(position.getShortMinor() + shortDelta);
        position.setNetMinor(position.getLongMinor() - position.getShortMinor());
        positions.save(position);
    }
}