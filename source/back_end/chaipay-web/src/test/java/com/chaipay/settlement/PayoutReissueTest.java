package com.chaipay.settlement;

import com.chaipay.channel.chaibank.ChaiBankService;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.settlement.entity.BankReturn;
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

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-011：银行退票登记凭证，改账户重出须有凭证且状态合法，新单用新账户。 */
class PayoutReissueTest {

    private SettlementPayoutRepository payouts;
    private BankReturnRepository returns;
    private LedgerService ledgerService;
    private PayoutService service;

    @BeforeEach
    void setUp() {
        payouts = mock(SettlementPayoutRepository.class);
        returns = mock(BankReturnRepository.class);
        ledgerService = mock(LedgerService.class);
        service = new PayoutService(payouts, mock(PayoutItemRepository.class), mock(PayoutApprovalRepository.class),
                mock(PayoutScheduleRepository.class), mock(SettlementItemRepository.class),
                ledgerService, mock(OutboxService.class), mock(SettlementHoldMapper.class),
                mock(ChaiBankService.class), mock(ReconPayoutGuard.class), returns);
    }

    private SettlementPayout submitted(String no) {
        SettlementPayout p = new SettlementPayout();
        p.setPayoutNo(no);
        p.setMerchantNo("M1");
        p.setCurrency("CNY");
        p.setNetMinor(50000L);
        p.setStatus(Enums.PayoutStatus.SUBMITTED);
        return p;
    }

    @Test
    void 退票登记银行凭证() {
        when(payouts.findByPayoutNo("PYO1")).thenReturn(Optional.of(submitted("PYO1")));

        service.reverse("PYO1", Enums.PayoutStatus.RETURNED, "账号已注销");

        ArgumentCaptor<BankReturn> captor = ArgumentCaptor.forClass(BankReturn.class);
        verify(returns).insert(captor.capture());
        assertEquals("PYO1", captor.getValue().getPayoutNo());
        assertEquals(50000L, captor.getValue().getAmountMinor());
        assertEquals("账号已注销", captor.getValue().getReturnReason());
    }

    @Test
    void 置失败不登记退票凭证() {
        when(payouts.findByPayoutNo("PYO1")).thenReturn(Optional.of(submitted("PYO1")));

        service.reverse("PYO1", Enums.PayoutStatus.FAILED, "通道故障");

        verify(returns, never()).insert(any(BankReturn.class));
    }

    @Test
    void 非退票状态不能重出() {
        when(payouts.findByPayoutNo("PYO1")).thenReturn(Optional.of(submitted("PYO1")));
        assertThrows(BizException.class, () -> service.reissue("PYO1", "NEW-ACC"));
        verify(returns, never()).insert(any(BankReturn.class));
    }

    @Test
    void 缺退票凭证不能重出() {
        SettlementPayout returned = submitted("PYO1");
        returned.setStatus(Enums.PayoutStatus.RETURNED);
        when(payouts.findByPayoutNo("PYO1")).thenReturn(Optional.of(returned));
        when(returns.findByPayoutNo("PYO1")).thenReturn(List.of());

        assertThrows(BizException.class, () -> service.reissue("PYO1", "NEW-ACC"));
    }

    @Test
    void 空新账户不能重出() {
        SettlementPayout returned = submitted("PYO1");
        returned.setStatus(Enums.PayoutStatus.RETURNED);
        when(payouts.findByPayoutNo("PYO1")).thenReturn(Optional.of(returned));

        assertThrows(BizException.class, () -> service.reissue("PYO1", "  "));
    }

    @Test
    void 有凭证的重出生成新单并换账户() {
        SettlementPayout returned = submitted("PYO1");
        returned.setStatus(Enums.PayoutStatus.RETURNED);
        when(payouts.findByPayoutNo("PYO1")).thenReturn(Optional.of(returned));
        BankReturn br = new BankReturn();
        br.setPayoutNo("PYO1");
        when(returns.findByPayoutNo("PYO1")).thenReturn(List.of(br));

        // create 依赖：账本有可结余额、无政策、无未完成单、有可结交易
        when(ledgerService.balanceOf("L-PAYABLE:M1:CNY")).thenReturn(-50000L);
        when(payouts.existsPending("M1", "CNY")).thenReturn(false);
        when(payouts.maxPeriodEnd("M1", "CNY")).thenReturn(null);
        // 重新构造带完整 stub 的 PayoutService：payoutTrades 为空也能生成净额=payable 的单
        SettlementItemRepository batchItems = mock(SettlementItemRepository.class);
        when(batchItems.payoutTrades(anyString(), anyString(), any())).thenReturn(List.of());
        PayoutScheduleRepository schedules = mock(PayoutScheduleRepository.class);
        when(schedules.findByScopeAndStatusOrderByIdDesc(any(), any())).thenReturn(List.of());
        SettlementHoldMapper holds = mock(SettlementHoldMapper.class);
        when(holds.selectList(any())).thenReturn(List.of());
        PayoutService svc = new PayoutService(payouts, mock(PayoutItemRepository.class),
                mock(PayoutApprovalRepository.class), schedules, batchItems, ledgerService,
                mock(OutboxService.class), holds, mock(ChaiBankService.class),
                mock(ReconPayoutGuard.class), returns);

        SettlementPayout fresh = svc.reissue("PYO1", "NEW-ACC");

        assertEquals("NEW-ACC", fresh.getSettleAccountNo());
        assertEquals(Enums.PayoutStatus.CALCULATED, fresh.getStatus());
        assertEquals(50000L, fresh.getNetMinor());
    }
}
