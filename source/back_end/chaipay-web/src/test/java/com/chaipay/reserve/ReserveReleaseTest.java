package com.chaipay.reserve;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.merchant.repository.MerchantRepository;
import com.chaipay.outbox.OutboxService;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.reserve.service.ReserveService;
import com.chaipay.settlement.entity.SettlementHold;
import com.chaipay.settlement.entity.SettlementRelease;
import com.chaipay.settlement.mapper.SettlementHoldMapper;
import com.chaipay.settlement.mapper.SettlementReleaseMapper;
import com.chaipay.settlement.repository.SettlementBatchRepository;
import com.chaipay.settlement.repository.SettlementItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** F-024：暂扣释放的类型差异、幂等与原因留痕。 */
class ReserveReleaseTest {

    private SettlementHoldMapper holds;
    private SettlementReleaseMapper releases;
    private LedgerService ledgerService;
    private ReserveService service;
    private SettlementHold hold;

    @BeforeEach
    void setUp() {
        holds = mock(SettlementHoldMapper.class);
        releases = mock(SettlementReleaseMapper.class);
        SettlementBatchRepository batches = mock(SettlementBatchRepository.class);
        SettlementItemRepository batchItems = mock(SettlementItemRepository.class);
        PaymentIntentRepository intents = mock(PaymentIntentRepository.class);
        MerchantRepository merchants = mock(MerchantRepository.class);
        ledgerService = mock(LedgerService.class);
        OutboxService outbox = mock(OutboxService.class);
        service = new ReserveService(holds, releases, batches, batchItems, intents,
                merchants, ledgerService, outbox);
        when(merchants.findByMerchantNo("M1")).thenReturn(Optional.empty());

        hold = new SettlementHold();
        hold.setHoldNo("HLD1");
        hold.setMerchantNo("M1");
        hold.setCurrency("CNY");
        hold.setAmountMinor(101500L);
        hold.setReason("拒付开案 DSP1 暂扣");
        hold.setStatus(Enums.HoldStatus.HOLDING);
        hold.setHoldType(Enums.HoldType.DISPUTE);
        when(holds.selectOne(any())).thenReturn(hold);
    }

    @Test
    void 拒付型暂扣释放不做账本转移但保留原因与流水() {
        service.release("HLD1", "拒付结案释放");

        verifyNoInteractions(ledgerService);
        verify(releases).insert(any(SettlementRelease.class));
        ArgumentCaptor<SettlementHold> captor = ArgumentCaptor.forClass(SettlementHold.class);
        verify(holds).updateById(captor.capture());
        assertEquals(Enums.HoldStatus.RELEASED, captor.getValue().getStatus());
        assertTrue(captor.getValue().getReason().contains("拒付结案释放"));
        assertTrue(captor.getValue().getReason().contains("释放 HRL"));
    }

    @Test
    void 重复释放幂等拒绝() {
        service.release("HLD1");
        assertThrows(BizException.class, () -> service.release("HLD1"));
        // 只产生一条释放流水，第二次被状态判断挡住
        verify(releases, times(1)).insert(any(SettlementRelease.class));
    }

    @Test
    void 保证金型暂扣释放才冲回账本() {
        hold.setHoldType(Enums.HoldType.RESERVE);
        service.release("HLD1");
        verify(ledgerService).post(any(), anyString(), anyList());
    }
}
