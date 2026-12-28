package com.chaipay.payment;

import com.chaipay.channel.adapter.AdapterRegistry;
import com.chaipay.channel.service.ChannelService;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.fx.service.DeclarationService;
import com.chaipay.fx.service.FxService;
import com.chaipay.ledger.service.LedgerService;
import com.chaipay.merchant.service.MerchantService;
import com.chaipay.outbox.OutboxService;
import com.chaipay.payment.entity.Refund;
import com.chaipay.payment.repository.PaymentAttemptRepository;
import com.chaipay.payment.repository.PaymentIntentRepository;
import com.chaipay.payment.repository.RefundRepository;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.spi.RefundEligibilityPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * F-023 最终防线：所有退款入口汇聚到 PaymentService，守卫拒绝时必须无资金副作用。
 * 端口由 platform 侧实现，这里只验证支付核心确实在放款前把了关。
 */
class PaymentRefundGuardTest {

    private RefundEligibilityPort eligibility;
    private RefundRepository refunds;
    private LedgerService ledger;
    private OutboxService outbox;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        eligibility = mock(RefundEligibilityPort.class);
        refunds = mock(RefundRepository.class);
        ledger = mock(LedgerService.class);
        outbox = mock(OutboxService.class);
        service = new PaymentService(
                mock(MerchantService.class), mock(FxService.class), mock(ChannelService.class),
                mock(com.chaipay.payment.service.RouterService.class), mock(AdapterRegistry.class),
                ledger, mock(com.chaipay.payment.service.RiskService.class),
                mock(com.chaipay.payment.service.IdempotencyService.class),
                mock(PaymentIntentRepository.class), mock(PaymentAttemptRepository.class),
                refunds, outbox, mock(DeclarationService.class), eligibility,
                mock(com.chaipay.fx.service.FxTraceService.class));
        doThrow(new BizException(HttpStatus.CONFLICT, "在途拒付案件，退款被拦截"))
                .when(eligibility).assertRefundable("INT1");
    }

    @Test
    void 商户自主退款被守卫拦截且不动账本不落退款单() {
        assertThrows(BizException.class, () -> service.refund("INT1", 1000L, "商户申请"));
        verify(eligibility).assertRefundable("INT1");
        verify(refunds, never()).save(any(Refund.class));
        verifyNoInteractions(ledger, outbox);
    }

    @Test
    void 代客退款挂单前被守卫拦截() {
        assertThrows(BizException.class,
                () -> service.createPendingRefund("INT1", 1000L, "客服申请", "TKT1", "operator"));
        verify(refunds, never()).save(any(Refund.class));
    }

    @Test
    void 复核执行出账前再次被守卫拦截() {
        Refund refund = new Refund();
        refund.setRefundNo("RFD1");
        refund.setIntentNo("INT1");
        refund.setStatus(Enums.RefundStatus.CREATED);
        when(refunds.findByRefundNo("RFD1")).thenReturn(refund);

        assertThrows(BizException.class, () -> service.executePendingRefund("RFD1", "approver"));
        verify(eligibility).assertRefundable("INT1");
        verifyNoInteractions(ledger);
    }

    @Test
    void 守卫放行时端口被正常调用一次() {
        // 用另一笔交易号，未 stub 为拒绝，走到后续流程（缺交易数据会抛，但守卫已先调用）
        assertThrows(RuntimeException.class, () -> service.refund("INT2", 1000L, "商户申请"));
        verify(eligibility).assertRefundable(anyString());
    }
}
