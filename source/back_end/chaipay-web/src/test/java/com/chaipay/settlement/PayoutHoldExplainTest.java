package com.chaipay.settlement;

import com.chaipay.channel.chaibank.ChaiBankService;
import com.chaipay.common.enums.Enums;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.settlement.entity.PayoutItem;
import com.chaipay.settlement.entity.SettlementHold;
import com.chaipay.settlement.entity.SettlementPayout;
import com.chaipay.settlement.mapper.SettlementHoldMapper;
import com.chaipay.settlement.repository.BankReturnRepository;
import com.chaipay.settlement.repository.PayoutApprovalRepository;
import com.chaipay.settlement.repository.PayoutItemRepository;
import com.chaipay.settlement.repository.PayoutScheduleRepository;
import com.chaipay.settlement.repository.SettlementItemRepository;
import com.chaipay.settlement.repository.SettlementPayoutRepository;
import com.chaipay.settlement.service.PayoutService;
import com.chaipay.settlement.service.ReconPayoutGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * F-024：出款侧把在扣暂扣从笼统差额拆成可解释明细，且净额不因解释而二次扣减。
 * 账本 payable=100000（已被 50000 暂扣扣过一次），交易明细 gross=150000、fee=0。
 */
class PayoutHoldExplainTest {

    private SettlementPayoutRepository payouts;
    private PayoutItemRepository payoutItems;
    private PayoutApprovalRepository approvalRepo;
    private PayoutScheduleRepository schedules;
    private SettlementItemRepository batchItems;
    private LedgerService ledgerService;
    private OutboxService outbox;
    private SettlementHoldMapper holds;
    private PayoutService service;

    @BeforeEach
    void setUp() {
        payouts = mock(SettlementPayoutRepository.class);
        payoutItems = mock(PayoutItemRepository.class);
        approvalRepo = mock(PayoutApprovalRepository.class);
        schedules = mock(PayoutScheduleRepository.class);
        batchItems = mock(SettlementItemRepository.class);
        ledgerService = mock(LedgerService.class);
        outbox = mock(OutboxService.class);
        holds = mock(SettlementHoldMapper.class);
        service = new PayoutService(payouts, payoutItems, approvalRepo, schedules, batchItems,
                ledgerService, outbox, holds, mock(ChaiBankService.class), mock(ReconPayoutGuard.class),
                mock(BankReturnRepository.class));

        when(ledgerService.balanceOf("L-PAYABLE:M1:CNY")).thenReturn(-100000L);
        when(schedules.findByScopeAndStatusOrderByIdDesc(any(), any())).thenReturn(List.of());
        when(payouts.existsPending("M1", "CNY")).thenReturn(false);
        when(payouts.maxPeriodEnd("M1", "CNY")).thenReturn(null);
        Map<String, Object> trade = new LinkedHashMap<>();
        trade.put("intent_no", "INT1");
        trade.put("gross_minor", 150000L);
        trade.put("channel_cost_minor", 0L);
        trade.put("settle_date", LocalDate.of(2026, 12, 20));
        when(batchItems.payoutTrades(anyString(), anyString(), any())).thenReturn(List.of(trade));
    }

    private SettlementHold hold(String no, long amount) {
        SettlementHold h = new SettlementHold();
        h.setHoldNo(no);
        h.setMerchantNo("M1");
        h.setCurrency("CNY");
        h.setAmountMinor(amount);
        h.setStatus(Enums.HoldStatus.HOLDING);
        h.setHoldType(Enums.HoldType.DISPUTE);
        return h;
    }

    private List<PayoutItem> savedItems() {
        ArgumentCaptor<PayoutItem> captor = ArgumentCaptor.forClass(PayoutItem.class);
        verify(payoutItems, atLeastOnce()).save(captor.capture());
        return new ArrayList<>(captor.getAllValues());
    }

    @Test
    void 暂扣拆成可解释明细且净额保持不变() {
        when(holds.selectList(any())).thenReturn(List.of(hold("HLD1", 30000L), hold("HLD2", 20000L)));

        SettlementPayout payout = service.create("M1", "CNY");

        assertEquals(100000L, payout.getNetMinor(), "净额必须仍是账本 payable，不得二次扣减");
        assertEquals(0L, payout.getAdjustMinor(), "差额已被暂扣解释完，剩余调账应为 0");

        List<PayoutItem> items = savedItems();
        List<PayoutItem> holdLines = items.stream()
                .filter(i -> PayoutItem.HOLD.equals(i.getSourceType())).toList();
        assertEquals(2, holdLines.size());
        assertTrue(holdLines.stream().anyMatch(i -> "HLD1".equals(i.getSourceNo()) && i.getAmountMinor() == -30000L));
        assertTrue(holdLines.stream().anyMatch(i -> "HLD2".equals(i.getSourceNo()) && i.getAmountMinor() == -20000L));
        assertTrue(items.stream().noneMatch(i -> PayoutItem.ADJUST.equals(i.getSourceType())));

        long sum = items.stream().mapToLong(PayoutItem::getAmountMinor).sum();
        assertEquals(payout.getNetMinor(), sum, "明细合计必须等于出款净额");
    }

    @Test
    void 无暂扣时行为与改造前一致() {
        when(holds.selectList(any())).thenReturn(List.of());

        SettlementPayout payout = service.create("M1", "CNY");

        assertEquals(100000L, payout.getNetMinor());
        assertEquals(-50000L, payout.getAdjustMinor());
        List<PayoutItem> items = savedItems();
        assertTrue(items.stream().noneMatch(i -> PayoutItem.HOLD.equals(i.getSourceType())));
        assertTrue(items.stream().anyMatch(i -> PayoutItem.ADJUST.equals(i.getSourceType())
                && i.getAmountMinor() == -50000L));
        assertEquals(payout.getNetMinor(), items.stream().mapToLong(PayoutItem::getAmountMinor).sum());
    }
}
