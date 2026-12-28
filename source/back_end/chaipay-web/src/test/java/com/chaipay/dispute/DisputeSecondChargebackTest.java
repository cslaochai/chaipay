package com.chaipay.dispute;

import com.chaipay.common.enums.Enums;
import com.chaipay.dispute.entity.ChargebackDocument;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-009：银行单号互通幂等、二次拒付可开案且不重复动账、举证材料落表、时限可配。 */
class DisputeSecondChargebackTest {

    private DisputeRepository repository;
    private PaymentService paymentService;
    private LedgerService ledgerService;
    private OutboxService outbox;
    private SettlementHoldMapper holds;
    private ChargebackDocumentRepository documents;
    private DisputeTiming timing;
    private DisputeService service;

    @BeforeEach
    void setUp() {
        repository = mock(DisputeRepository.class);
        paymentService = mock(PaymentService.class);
        ledgerService = mock(LedgerService.class);
        outbox = mock(OutboxService.class);
        holds = mock(SettlementHoldMapper.class);
        documents = mock(ChargebackDocumentRepository.class);
        timing = new DisputeTiming();
        service = new DisputeService(repository, paymentService, ledgerService, outbox, holds,
                timing, documents);

        PaymentIntent intent = new PaymentIntent();
        intent.setIntentNo("INT1");
        intent.setMerchantNo("M1");
        intent.setAmountMinor(100000L);
        intent.setCurrency("CNY");
        intent.setSettleCurrency("CNY");
        intent.setSettleAmountMinor(100000L);
        intent.setChannelCode("VISA");
        intent.setChannelCostMinor(0L);
        intent.setStatus(Enums.PaymentStatus.CAPTURED);
        when(paymentService.requireIntent("INT1")).thenReturn(intent);
        when(repository.findByIntentNoOrderByIdAsc("INT1")).thenReturn(List.of());
        when(repository.findByBankRef(anyString())).thenReturn(List.of());
    }

    @Test
    void 同一银行单号重复下发幂等返回原案且不重复动账() {
        Dispute existing = new Dispute();
        existing.setDisputeNo("DSP0");
        existing.setStatus(Enums.DisputeStatus.EVIDENCE_SUBMITTED);
        when(repository.findByBankRef(anyString())).thenReturn(List.of(existing));

        Dispute result = service.open("INT1", "4855", "CB-BANK-001");

        assertEquals(existing, result, "银行单号已存在，返回平台原案，状态一致");
        verify(ledgerService, never()).post(any(), anyString(), anyList());
        verify(holds, never()).insert(any(SettlementHold.class));
    }

    @Test
    void 不同银行单号可开二次拒付且不重复扣本金不登记hold() {
        Dispute first = new Dispute();
        first.setDisputeNo("DSP0");
        when(repository.findByIntentNoOrderByIdAsc("INT1")).thenReturn(List.of(first));

        Dispute second = service.open("INT1", "4863", "CB-BANK-002");

        assertEquals(Enums.DisputeStatus.WARNING, second.getStatus(), "关联案先挂预警，不重复判定扣款");
        assertTrue(second.getNote().contains("CB-BANK-002"));
        assertTrue(second.getNote().contains("关联拒付案"));
        // 本金已在首案扣回，不得重复扣减
        verify(ledgerService, never()).post(any(), anyString(), anyList());
        verify(holds, never()).insert(any(SettlementHold.class));
    }

    @Test
    void 首案仍走原口径扣款并登记hold() {
        Dispute first = service.open("INT1", "4855", "CB-BANK-001");

        assertEquals(Enums.DisputeStatus.CHARGEBACK_OPENED, first.getStatus());
        assertTrue(first.getNote().startsWith("BANK_REF:CB-BANK-001"));
        verify(ledgerService, times(1)).post(any(), anyString(), anyList());
        verify(holds, times(1)).insert(any(SettlementHold.class));
    }

    @Test
    void 举证期可配置() {
        timing.setEvidenceDays(21);
        Dispute d = service.open("INT1", "4855", "CB-BANK-001");
        LocalDateTime deadline = d.getEvidenceDeadline();
        assertTrue(deadline.isAfter(LocalDateTime.now().plusDays(20)),
                "举证截止应按配置的 21 天，而非写死 7 天");
    }

    @Test
    void 提交举证落材料凭证且不覆盖银行单号() {
        Dispute d = new Dispute();
        d.setDisputeNo("DSP1");
        d.setNote("BANK_REF:CB-BANK-001|");
        when(repository.findByDisputeNo("DSP1")).thenReturn(Optional.of(d));
        when(documents.findByDisputeAndType("DSP1", "SIGNATURE")).thenReturn(List.of());

        service.submitEvidence("DSP1", "已提交签名凭证", "SIGNATURE", "oss://sig/1.png");

        assertEquals("CB-BANK-001", com.chaipay.dispute.service.DisputeBankRef.extract(d.getNote()));
        assertTrue(com.chaipay.dispute.service.DisputeBankRef.body(d.getNote()).contains("已提交签名凭证"));
        ArgumentCaptor<ChargebackDocument> captor = ArgumentCaptor.forClass(ChargebackDocument.class);
        verify(documents).insert(captor.capture());
        assertEquals("DSP1", captor.getValue().getDisputeNo());
        assertEquals("SIGNATURE", captor.getValue().getDocType());
        assertEquals("oss://sig/1.png", captor.getValue().getFileUrl());
    }

    @Test
    void 相同材料不重复落表() {
        Dispute d = new Dispute();
        d.setDisputeNo("DSP1");
        when(repository.findByDisputeNo("DSP1")).thenReturn(Optional.of(d));
        ChargebackDocument existing = new ChargebackDocument();
        existing.setDisputeNo("DSP1");
        existing.setFileUrl("oss://sig/1.png");
        when(documents.findByDisputeAndType("DSP1", "SIGNATURE")).thenReturn(List.of(existing));

        service.submitEvidence("DSP1", "再次说明", "SIGNATURE", "oss://sig/1.png");

        verify(documents, never()).insert(any(ChargebackDocument.class));
    }

    @Test
    void 按银行单号可查平台案件() {
        Dispute d = new Dispute();
        when(repository.findByBankRef(anyString())).thenReturn(List.of(d));
        assertEquals(1, service.findByBankRef("CB-BANK-001").size());
        assertTrue(service.findByBankRef("  ").isEmpty());
    }
}
