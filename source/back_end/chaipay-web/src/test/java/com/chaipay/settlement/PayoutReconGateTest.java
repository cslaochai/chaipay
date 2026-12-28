package com.chaipay.settlement;

import com.chaipay.channel.chaibank.ChaiBankService;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.settlement.entity.BankReconDiff;
import com.chaipay.settlement.entity.SettlementPayout;
import com.chaipay.settlement.mapper.SettlementHoldMapper;
import com.chaipay.settlement.repository.BankReconDiffRepository;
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

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-010：出款复核通过（唯一资金边界）挂对账门禁，拒绝时不得产生任何记账/回执副作用。 */
class PayoutReconGateTest {

    private SettlementPayoutRepository payouts;
    private PayoutApprovalRepository approvalRepo;
    private LedgerService ledgerService;
    private OutboxService outbox;
    private BankReconDiffRepository diffs;
    private PayoutService service;

    @BeforeEach
    void setUp() {
        payouts = mock(SettlementPayoutRepository.class);
        approvalRepo = mock(PayoutApprovalRepository.class);
        ledgerService = mock(LedgerService.class);
        outbox = mock(OutboxService.class);
        diffs = mock(BankReconDiffRepository.class);
        ReconPayoutGuard guard = new ReconPayoutGuard(diffs);
        ChaiBankService chaiBank = mock(ChaiBankService.class);
        when(chaiBank.submitPayout(any(), any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn(ChaiBankService.PayoutSubmit.skipped());
        service = new PayoutService(payouts, mock(PayoutItemRepository.class), approvalRepo,
                mock(PayoutScheduleRepository.class), mock(SettlementItemRepository.class),
                ledgerService, outbox, mock(SettlementHoldMapper.class),
                chaiBank, guard, mock(BankReturnRepository.class));

        SettlementPayout payout = new SettlementPayout();
        payout.setPayoutNo("PYO1");
        payout.setMerchantNo("M1");
        payout.setCurrency("CNY");
        payout.setNetMinor(50000L);
        payout.setStatus(Enums.PayoutStatus.PENDING_APPROVAL);
        when(payouts.findByPayoutNo("PYO1")).thenReturn(Optional.of(payout));
        when(approvalRepo.findLastApply("PYO1")).thenReturn(null);
    }

    private BankReconDiff open() {
        BankReconDiff d = new BankReconDiff();
        d.setDiffType("AMOUNT_DIFF");
        d.setRefNo("STL1");
        d.setStatus("OPEN");
        return d;
    }

    @Test
    void 存在未决差异时approve被拦截且无资金副作用() {
        when(diffs.listOpen()).thenReturn(List.of(open()));

        BizException ex = assertThrows(BizException.class,
                () -> service.approve("PYO1", "fin01", "通过"));

        assertTrue(ex.getMessage().contains("对账未通过"));
        verify(ledgerService, never()).post(any(), any(), any());
        verify(payouts, never()).save(any(SettlementPayout.class));
        verify(outbox, never()).publish(any(), any(), any());
    }

    @Test
    void 无未决差异时approve正常放行并记账() {
        when(diffs.listOpen()).thenReturn(List.of());

        service.approve("PYO1", "fin01", "通过");

        verify(ledgerService).post(any(), any(), any());
        verify(payouts).save(any(SettlementPayout.class));
    }
}
