package com.chaipay.fx.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.fx.entity.FxDeal;
import com.chaipay.fx.entity.FxDealAllocation;
import com.chaipay.fx.entity.FxGainLoss;
import com.chaipay.fx.entity.FxQuote;
import com.chaipay.fx.entity.FxQuoteUsage;
import com.chaipay.fx.repository.FxDealAllocationRepository;
import com.chaipay.fx.repository.FxDealRepository;
import com.chaipay.fx.repository.FxGainLossRepository;
import com.chaipay.fx.repository.FxQuoteRepository;
import com.chaipay.fx.repository.FxQuoteUsageRepository;
import com.chaipay.fx.vo.FxTraceVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 换汇回溯：把「业务单 → 报价使用 → 报价 → 成交分摊 → 成交 → 损益凭证」串成一条可举证的链。
 *
 * <p>点差透明化：报价的客户价与中间价之差不再只是隐性价差，而是以「汇兑服务费」口径显式给出
 * （{@link #transparentServiceFee}），并随成交分摊和损益凭证落表，毛利口径才完整。
 *
 * <p>登记均幂等（报价号+业务单号 / 成交号+业务单号），重跑支付或交割不会重复落记录。
 */
@Service
public class FxTraceService {

    private final FxQuoteUsageRepository usages;
    private final FxDealAllocationRepository allocations;
    private final FxQuoteRepository quotes;
    private final FxDealRepository deals;
    private final FxGainLossRepository gainLosses;
    private final FxService fxService;

    public FxTraceService(FxQuoteUsageRepository usages, FxDealAllocationRepository allocations,
                          FxQuoteRepository quotes, FxDealRepository deals,
                          FxGainLossRepository gainLosses, FxService fxService) {
        this.usages = usages;
        this.allocations = allocations;
        this.quotes = quotes;
        this.deals = deals;
        this.gainLosses = gainLosses;
        this.fxService = fxService;
    }

    /**
     * 登记报价被某笔业务单使用（幂等）。
     *
     * @param quoteNo        报价号
     * @param refNo          业务单号（支付意图号 / 出款单号）
     * @param usedAmountMinor 使用的 base 金额（分）
     * @return 使用记录
     */
    @Transactional
    public FxQuoteUsage recordUsage(String quoteNo, String refNo, long usedAmountMinor) {
        return usages.findByQuoteAndRef(quoteNo, refNo).orElseGet(() -> {
            FxQuoteUsage usage = new FxQuoteUsage();
            usage.setUsageNo(IdGen.next("FQU"));
            usage.setQuoteNo(quoteNo);
            usage.setRefNo(refNo);
            usage.setUsedAmountMinor(usedAmountMinor);
            usage.setUsedAt(LocalDateTime.now());
            usages.insert(usage);
            return usage;
        });
    }

    /**
     * 登记成交分摊到某笔业务单（幂等）。
     *
     * @param dealNo     成交号
     * @param refType    TRADE / PAYOUT
     * @param refNo      业务单号
     * @param amountMinor 分摊金额（分）
     * @return 分摊记录
     */
    @Transactional
    public FxDealAllocation allocate(String dealNo, String refType, String refNo, long amountMinor) {
        return allocations.findByDealAndRef(dealNo, refType, refNo).orElseGet(() -> {
            FxDealAllocation alloc = new FxDealAllocation();
            alloc.setAllocNo(IdGen.next("FDA"));
            alloc.setDealNo(dealNo);
            alloc.setRefType(refType);
            alloc.setRefNo(refNo);
            alloc.setAmountMinor(amountMinor);
            allocations.insert(alloc);
            return alloc;
        });
    }

    /**
     * 成交时把分摊登记到该报价用过的每笔业务单（幂等）。
     *
     * <p>一张报价可能被多笔交易用掉，按 usage 逐笔分摊，成交号与业务单号一一挂上，
     * 回溯时才能从成交反查业务单、从业务单反查成交。
     *
     * @param dealNo 成交号
     * @param quoteNo 报价号
     */
    @Transactional
    public void allocateTradeForQuote(String dealNo, String quoteNo) {
        for (FxQuoteUsage usage : usages.findByQuoteNo(quoteNo)) {
            allocate(dealNo, FxDealAllocation.TRADE, usage.getRefNo(), usage.getUsedAmountMinor());
        }
    }

    /**
     * 透明汇兑服务费：客户按中间价本应收到的金额，与实际按客户价收到的金额之差。
     *
     * <p>等于该笔金额上的点差收益，作为「服务费」而非隐性价差对外披露，符合不得不当价差牟利的口径。
     *
     * @param baseMinor 卖出 base 金额（分）
     * @param quote     锁汇报价
     * @return 服务费（分，买入币种）
     */
    public long transparentServiceFee(long baseMinor, FxQuote quote) {
        long atMid = fxService.convertAtMid(baseMinor, quote.getBaseCurrency(), quote);
        long atClient = fxService.convert(baseMinor, quote.getBaseCurrency(), quote);
        return Math.max(0, atMid - atClient);
    }

    /**
     * 按业务单号回溯完整换汇口径：报价、成交价、点差/服务费、成交与凭证。
     *
     * @param refNo 业务单号
     * @return 回溯结果
     */
    public FxTraceVO trace(String refNo) {
        List<FxQuoteUsage> usageList = usages.findByRefNo(refNo);
        if (usageList.isEmpty()) {
            throw new BizException("该业务单没有换汇报价使用记录：" + refNo);
        }
        FxQuoteUsage usage = usageList.get(0);
        FxQuote quote = quotes.findByQuoteNo(usage.getQuoteNo())
                .orElseThrow(() -> new BizException("报价单不存在：" + usage.getQuoteNo()));

        long serviceFee = transparentServiceFee(usage.getUsedAmountMinor(), quote);
        FxDeal deal = deals.findByQuoteNo(quote.getQuoteNo()).orElse(null);
        FxGainLoss gainLoss = deal != null && deal.getVoucherNo() != null
                ? gainLosses.findByVoucherNo(deal.getVoucherNo()).orElse(null) : null;
        List<FxDealAllocation> allocs = deal == null ? List.of()
                : allocations.findByRefNo(refNo);

        return new FxTraceVO(refNo, quote.getQuoteNo(), quote.getBaseCurrency(), quote.getQuoteCurrency(),
                quote.getMidRate(), quote.getClientRate(), quote.getSpreadBps(),
                usage.getUsedAmountMinor(), serviceFee,
                deal == null ? null : deal.getDealNo(),
                deal == null ? null : deal.getRate(),
                deal == null ? null : deal.getConvertedMinor(),
                deal == null ? null : deal.getVoucherNo(),
                gainLoss == null ? null : gainLoss.getGlNo(),
                gainLoss == null ? 0 : gainLoss.getNetMinor(),
                allocs.size());
    }
}
