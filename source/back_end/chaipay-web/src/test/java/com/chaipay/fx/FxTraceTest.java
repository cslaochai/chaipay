package com.chaipay.fx;

import com.chaipay.common.exception.BizException;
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
import com.chaipay.fx.service.FxService;
import com.chaipay.fx.service.FxTraceService;
import com.chaipay.fx.vo.FxTraceVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-005：报价使用、成交分摊、点差/服务费透明化与全链回溯。 */
class FxTraceTest {

    private FxQuoteUsageRepository usages;
    private FxDealAllocationRepository allocations;
    private FxQuoteRepository quotes;
    private FxDealRepository deals;
    private FxGainLossRepository gainLosses;
    private FxService fxService;
    private FxTraceService service;

    private FxQuote quote;

    @BeforeEach
    void setUp() {
        usages = mock(FxQuoteUsageRepository.class);
        allocations = mock(FxDealAllocationRepository.class);
        quotes = mock(FxQuoteRepository.class);
        deals = mock(FxDealRepository.class);
        gainLosses = mock(FxGainLossRepository.class);
        fxService = mock(FxService.class);
        service = new FxTraceService(usages, allocations, quotes, deals, gainLosses, fxService);

        quote = new FxQuote();
        quote.setQuoteNo("FXQ1");
        quote.setBaseCurrency("USD");
        quote.setQuoteCurrency("CNY");
        quote.setMidRate(new BigDecimal("7.100000"));
        quote.setClientRate(new BigDecimal("7.075150")); // 中间价 * (1-35bps)
        quote.setSpreadBps(35);
    }

    @Test
    void 登记报价使用幂等() {
        when(usages.findByQuoteAndRef("FXQ1", "INT1")).thenReturn(Optional.empty());
        FxQuoteUsage usage = service.recordUsage("FXQ1", "INT1", 100000L);
        assertEquals("FXQ1", usage.getQuoteNo());
        assertEquals("INT1", usage.getRefNo());
        assertEquals(100000L, usage.getUsedAmountMinor());
        verify(usages).insert(any(FxQuoteUsage.class));

        when(usages.findByQuoteAndRef("FXQ1", "INT1")).thenReturn(Optional.of(usage));
        service.recordUsage("FXQ1", "INT1", 100000L);
        verify(usages, times(1)).insert(any(FxQuoteUsage.class));
    }

    @Test
    void 透明服务费等于中间价与客户价差额() {
        when(fxService.convertAtMid(100000L, "USD", quote)).thenReturn(710000L);
        when(fxService.convert(100000L, "USD", quote)).thenReturn(707515L);

        assertEquals(2485L, service.transparentServiceFee(100000L, quote));
    }

    @Test
    void 服务费不为负() {
        when(fxService.convertAtMid(100000L, "USD", quote)).thenReturn(707000L);
        when(fxService.convert(100000L, "USD", quote)).thenReturn(708000L);
        assertEquals(0L, service.transparentServiceFee(100000L, quote));
    }

    @Test
    void 成交分摊按报价使用逐笔登记() {
        FxQuoteUsage u1 = new FxQuoteUsage();
        u1.setQuoteNo("FXQ1"); u1.setRefNo("INT1"); u1.setUsedAmountMinor(60000L);
        FxQuoteUsage u2 = new FxQuoteUsage();
        u2.setQuoteNo("FXQ1"); u2.setRefNo("INT2"); u2.setUsedAmountMinor(40000L);
        when(usages.findByQuoteNo("FXQ1")).thenReturn(List.of(u1, u2));
        when(allocations.findByDealAndRef(any(), any(), any())).thenReturn(Optional.empty());

        service.allocateTradeForQuote("FXD1", "FXQ1");

        verify(allocations, times(2)).insert(any(FxDealAllocation.class));
    }

    @Test
    void 回溯串起报价成交点差与凭证() {
        FxQuoteUsage usage = new FxQuoteUsage();
        usage.setQuoteNo("FXQ1"); usage.setRefNo("INT1"); usage.setUsedAmountMinor(100000L);
        when(usages.findByRefNo("INT1")).thenReturn(List.of(usage));
        when(quotes.findByQuoteNo("FXQ1")).thenReturn(Optional.of(quote));
        when(fxService.convertAtMid(100000L, "USD", quote)).thenReturn(710000L);
        when(fxService.convert(100000L, "USD", quote)).thenReturn(707515L);

        FxDeal deal = new FxDeal();
        deal.setDealNo("FXD1");
        deal.setRate(quote.getClientRate());
        deal.setConvertedMinor(707515L);
        deal.setVoucherNo("VCH1");
        when(deals.findByQuoteNo("FXQ1")).thenReturn(Optional.of(deal));
        FxGainLoss gl = new FxGainLoss();
        gl.setGlNo("FXG1"); gl.setNetMinor(2485L);
        when(gainLosses.findByVoucherNo("VCH1")).thenReturn(Optional.of(gl));
        when(allocations.findByRefNo("INT1")).thenReturn(List.of(new FxDealAllocation()));

        FxTraceVO vo = service.trace("INT1");

        assertEquals("FXQ1", vo.quoteNo());
        assertEquals(35, vo.spreadBps());
        assertEquals(2485L, vo.serviceFeeMinor(), "透明服务费与损益净额同口径");
        assertEquals("FXD1", vo.dealNo());
        assertEquals("VCH1", vo.voucherNo());
        assertEquals("FXG1", vo.glNo());
        assertEquals(2485L, vo.netGainMinor());
        assertEquals(1, vo.allocationCount());
        assertNotNull(vo.midRate());
    }

    @Test
    void 无报价使用记录时回溯报错() {
        when(usages.findByRefNo("INTX")).thenReturn(List.of());
        assertThrows(BizException.class, () -> service.trace("INTX"));
    }

    @Test
    void 分摊幂等不重复插入() {
        FxQuoteUsage u1 = new FxQuoteUsage();
        u1.setQuoteNo("FXQ1"); u1.setRefNo("INT1"); u1.setUsedAmountMinor(60000L);
        when(usages.findByQuoteNo("FXQ1")).thenReturn(List.of(u1));
        FxDealAllocation existing = new FxDealAllocation();
        when(allocations.findByDealAndRef("FXD1", "TRADE", "INT1")).thenReturn(Optional.of(existing));

        service.allocateTradeForQuote("FXD1", "FXQ1");

        verify(allocations, never()).insert(any(FxDealAllocation.class));
    }
}
