package com.chaipay.dispute;

import com.chaipay.common.enums.Enums;
import com.chaipay.dispute.entity.ChargebackLifecycle;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.ArbitrationRepository;
import com.chaipay.dispute.repository.ChargebackLifecycleRepository;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.dispute.repository.RepresentmentRepository;
import com.chaipay.dispute.service.DisputeFlowService;
import com.chaipay.dispute.service.DisputeTiming;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-009：阶段逾期后案件自动败诉结案，已结案案件不动，银行单号前缀不丢。 */
class DisputeOverdueLoseTest {

    private DisputeRepository disputes;
    private ChargebackLifecycleRepository lifecycles;
    private DisputeFlowService service;

    @BeforeEach
    void setUp() {
        disputes = mock(DisputeRepository.class);
        lifecycles = mock(ChargebackLifecycleRepository.class);
        service = new DisputeFlowService(disputes, lifecycles,
                mock(RepresentmentRepository.class), mock(ArbitrationRepository.class), new DisputeTiming());
    }

    private ChargebackLifecycle stage(String disputeNo, String stageName) {
        ChargebackLifecycle s = new ChargebackLifecycle();
        s.setDisputeNo(disputeNo);
        s.setStage(stageName);
        s.setDeadline(LocalDateTime.now().minusDays(1));
        return s;
    }

    @Test
    void 在途案件逾期自动判负并留痕() {
        when(lifecycles.findExpired(200)).thenReturn(List.of(stage("DSP1", "REPRESENTMENT")));
        Dispute d = new Dispute();
        d.setDisputeNo("DSP1");
        d.setStatus(Enums.DisputeStatus.EVIDENCE_SUBMITTED);
        d.setNote("BANK_REF:CB-1|");
        when(disputes.findByDisputeNo("DSP1")).thenReturn(Optional.of(d));

        assertEquals(1, service.expireOverdue());

        assertEquals(Enums.DisputeStatus.LOST, d.getStatus());
        assertTrue(d.getResolvedAt() != null);
        assertEquals("CB-1", com.chaipay.dispute.service.DisputeBankRef.extract(d.getNote()),
                "结案备注不得冲掉银行单号");
        assertTrue(d.getNote().contains("自动败诉"));
        verify(disputes).save(any(Dispute.class));
    }

    @Test
    void 已结案案件逾期不再改动() {
        when(lifecycles.findExpired(200)).thenReturn(List.of(stage("DSP1", "REPRESENTMENT")));
        Dispute d = new Dispute();
        d.setDisputeNo("DSP1");
        d.setStatus(Enums.DisputeStatus.WON);
        when(disputes.findByDisputeNo("DSP1")).thenReturn(Optional.of(d));

        service.expireOverdue();

        assertEquals(Enums.DisputeStatus.WON, d.getStatus());
        verify(disputes, never()).save(any(Dispute.class));
    }

    @Test
    void 状态未知也按在途自动判负() {
        when(lifecycles.findExpired(200)).thenReturn(List.of(stage("DSP1", "RETRIEVAL")));
        Dispute d = new Dispute();
        d.setDisputeNo("DSP1");
        d.setStatus(null);
        when(disputes.findByDisputeNo("DSP1")).thenReturn(Optional.of(d));

        service.expireOverdue();

        assertEquals(Enums.DisputeStatus.LOST, d.getStatus(), "状态未知按在途处理，资金边界默认拒绝");
    }

    @Test
    void 阶段关闭留痕但案件查不到时不影响扫描() {
        when(lifecycles.findExpired(200)).thenReturn(List.of(stage("DSPX", "CHARGEBACK")));
        when(disputes.findByDisputeNo("DSPX")).thenReturn(Optional.empty());

        assertEquals(1, service.expireOverdue());
        verify(lifecycles).save(any(ChargebackLifecycle.class));
    }

    @Test
    void 时限可配影响新阶段截止() {
        DisputeTiming timing = new DisputeTiming();
        timing.setRetrievalDays(14);
        DisputeFlowService svc = new DisputeFlowService(disputes, lifecycles,
                mock(RepresentmentRepository.class), mock(ArbitrationRepository.class), timing);
        Dispute d = new Dispute();
        d.setDisputeNo("DSP1");
        d.setStatus(Enums.DisputeStatus.WARNING);
        when(disputes.findByDisputeNo("DSP1")).thenReturn(Optional.of(d));
        when(lifecycles.findOpenStage("DSP1")).thenReturn(Optional.empty());

        ChargebackLifecycle opened = svc.open("DSP1", "开案");

        assertTrue(opened.getDeadline().isAfter(LocalDateTime.now().plusDays(13)),
                "调单阶段截止应按配置的 14 天");
    }
}
