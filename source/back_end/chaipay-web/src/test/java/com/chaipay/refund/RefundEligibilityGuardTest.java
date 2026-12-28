package com.chaipay.refund;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.refund.service.RefundEligibilityGuard;
import com.chaipay.settlement.split.entity.SplitRecord;
import com.chaipay.settlement.split.repository.SplitRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F-023：退款前置守卫的拒绝 / 放行行为契约。 */
class RefundEligibilityGuardTest {

    private SplitRecordRepository splits;
    private DisputeRepository disputes;
    private RefundEligibilityGuard guard;

    @BeforeEach
    void setUp() {
        splits = mock(SplitRecordRepository.class);
        disputes = mock(DisputeRepository.class);
        guard = new RefundEligibilityGuard(splits, disputes);
    }

    private SplitRecord split(String status) {
        SplitRecord r = new SplitRecord();
        r.setSplitNo("SPL1");
        r.setIntentNo("INT1");
        r.setStatus(status);
        return r;
    }

    private Dispute dispute(Enums.DisputeStatus status) {
        Dispute d = new Dispute();
        d.setDisputeNo("DSP1");
        d.setIntentNo("INT1");
        d.setStatus(status);
        return d;
    }

    @Test
    void 已分账未回退不得退款且短路不再查拒付() {
        when(splits.listByIntent("INT1"))
                .thenReturn(List.of(split("CREATED"), split("SETTLED")));
        BizException ex = assertThrows(BizException.class, () -> guard.assertRefundable("INT1"));
        assertTrue(ex.getMessage().contains("未回退分账"));
        assertTrue(ex.getMessage().contains("待结算 1 条、已结算 1 条"));
        verify(disputes, never()).findByIntentNoOrderByIdAsc(anyString());
    }

    @Test
    void 三种在途拒付状态均拦截退款() {
        when(splits.listByIntent("INT1")).thenReturn(List.of());
        for (Enums.DisputeStatus status : List.of(Enums.DisputeStatus.WARNING,
                Enums.DisputeStatus.CHARGEBACK_OPENED, Enums.DisputeStatus.EVIDENCE_SUBMITTED)) {
            when(disputes.findByIntentNoOrderByIdAsc("INT1"))
                    .thenReturn(List.of(dispute(status)));
            BizException ex = assertThrows(BizException.class, () -> guard.assertRefundable("INT1"));
            assertTrue(ex.getMessage().contains("在途拒付案件"));
            assertTrue(ex.getMessage().contains(status.name()));
        }
    }

    @Test
    void 拒付状态未知时默认拒绝() {
        when(splits.listByIntent("INT1")).thenReturn(List.of());
        when(disputes.findByIntentNoOrderByIdAsc("INT1"))
                .thenReturn(List.of(dispute(null)));
        BizException ex = assertThrows(BizException.class, () -> guard.assertRefundable("INT1"));
        assertTrue(ex.getMessage().contains("未知"));
    }

    @Test
    void 已结案拒付不阻断退款() {
        when(splits.listByIntent("INT1")).thenReturn(List.of());
        when(disputes.findByIntentNoOrderByIdAsc("INT1"))
                .thenReturn(List.of(dispute(Enums.DisputeStatus.WON),
                        dispute(Enums.DisputeStatus.LOST),
                        dispute(Enums.DisputeStatus.ACCEPTED)));
        assertDoesNotThrow(() -> guard.assertRefundable("INT1"));
    }

    @Test
    void 正常订单保持放行() {
        when(splits.listByIntent("INT1")).thenReturn(List.of());
        when(disputes.findByIntentNoOrderByIdAsc("INT1")).thenReturn(List.of());
        assertDoesNotThrow(() -> guard.assertRefundable("INT1"));
    }

    @Test
    void 仓储返回空值也按放行处理但缺交易号必须拒绝() {
        assertDoesNotThrow(() -> guard.assertRefundable("INT1"));
        assertThrows(BizException.class, () -> guard.assertRefundable(null));
        assertThrows(BizException.class, () -> guard.assertRefundable("  "));
    }
}
