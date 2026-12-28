package com.chaipay.dispute;

import com.chaipay.common.enums.Enums;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.ChargebackDocumentRepository;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.dispute.service.DisputeService;
import com.chaipay.dispute.service.DisputeTiming;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.settlement.entity.SettlementHold;
import com.chaipay.settlement.mapper.SettlementHoldMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-024：拒付开案登记 DISPUTE 暂扣，且资金只记一次账。 */
class DisputeHoldRegistrationTest {

    private DisputeRepository repository;
    private PaymentService paymentService;
    private LedgerService ledgerService;
    private OutboxService outbox;
    private SettlementHoldMapper holds;
    private DisputeService service;

    @BeforeEach
    void setUp() {
        repository = mock(DisputeRepository.class);
        paymentService = mock(PaymentService.class);
        ledgerService = mock(LedgerService.class);
        outbox = mock(OutboxService.class);
        holds = mock(SettlementHoldMapper.class);
        service = new DisputeService(repository, paymentService, ledgerService, outbox, holds,
                new DisputeTiming(), mock(ChargebackDocumentRepository.class));

        PaymentIntent intent = new PaymentIntent();
        intent.setIntentNo("INT1");
        intent.setMerchantNo("M1");
        intent.setAmountMinor(100000L);
        intent.setCurrency("CNY");
        intent.setSettleCurrency("CNY");
        intent.setSettleAmountMinor(100000L);
        intent.setChannelCostMinor(0L);
        intent.setStatus(Enums.PaymentStatus.CAPTURED);
        when(paymentService.requireIntent("INT1")).thenReturn(intent);
        when(repository.findByIntentNoOrderByIdAsc("INT1")).thenReturn(List.of());
    }

    @Test
    void 开案登记DISPUTE暂扣且金额覆盖本金与处理费() {
        Dispute dispute = service.open("INT1", "4855");

        ArgumentCaptor<SettlementHold> captor = ArgumentCaptor.forClass(SettlementHold.class);
        verify(holds).insert(captor.capture());
        SettlementHold hold = captor.getValue();
        assertEquals(Enums.HoldType.DISPUTE, hold.getHoldType());
        assertEquals(Enums.HoldStatus.HOLDING, hold.getStatus());
        assertEquals("M1", hold.getMerchantNo());
        assertEquals("CNY", hold.getCurrency());
        assertEquals(101500L, hold.getAmountMinor(), "本金 100000 + 拒付处理费 1500");
        assertTrue(hold.getReason().contains(dispute.getDisputeNo()));
        assertEquals(Enums.DisputeStatus.CHARGEBACK_OPENED, dispute.getStatus());
    }

    @Test
    void 登记暂扣不得重复记账() {
        service.open("INT1", null);
        // 开案分录只有一次；hold 仅是留痕，不产生 RESERVE_HOLD 分录
        verify(ledgerService, times(1)).post(any(), anyString(), anyList());
    }

    @Test
    void 已有案件时拒绝重复开案且不登记暂扣() {
        Dispute existing = new Dispute();
        existing.setDisputeNo("DSP0");
        when(repository.findByIntentNoOrderByIdAsc("INT1")).thenReturn(List.of(existing));

        try {
            service.open("INT1", "4855");
        } catch (RuntimeException expected) {
            // 业务拒绝
        }
        verify(holds, times(0)).insert(any(SettlementHold.class));
        verify(ledgerService, times(0)).post(any(), anyString(), anyList());
    }
}
