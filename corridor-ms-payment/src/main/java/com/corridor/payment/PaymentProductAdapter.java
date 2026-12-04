package com.corridor.payment;

import com.corridor.payment.dto.PaymentDetail;
import com.corridor.spi.PaymentProductPort;
import com.corridor.spi.PaymentProductPort.IntentView;
import org.springframework.stereotype.Component;

/**
 * core-spi 契约的实现：把产品侧的动作翻译成支付核心的调用。
 *
 * <p>产品模块只依赖 core-spi，不 import 任何 com.corridor.payment.*；支付核心改动
 * 只要这层翻译还成立，产品侧不受影响。
 */
@Component
public class PaymentProductAdapter implements PaymentProductPort {

    private final PaymentService payments;

    public PaymentProductAdapter(PaymentService payments) {
        this.payments = payments;
    }

    @Override
    public IntentView createPending(CreatePendingCommand command) {
        return view(payments.createPending(command.merchantNo(), command.orderNo(), command.amountMinor(),
                command.currency(), command.country(), command.channelCode(), command.paymentMethod()));
    }

    @Override
    public IntentView confirmPaid(String intentNo, String channelRef, long paidAmountMinor) {
        return view(payments.confirmPaid(intentNo, channelRef, paidAmountMinor));
    }

    @Override
    public IntentView cancel(String intentNo) {
        return view(payments.cancel(intentNo));
    }

    @Override
    public IntentView refund(String intentNo, long amountMinor, String reason) {
        return view(payments.refund(intentNo, amountMinor, reason));
    }

    @Override
    public IntentView view(String intentNo) {
        return view(payments.detail(intentNo));
    }

    private IntentView view(PaymentDetail detail) {
        PaymentIntent intent = detail.intent();
        return new IntentView(intent.getIntentNo(), intent.getStatus().name(), intent.getAmountMinor(),
                intent.getRefundedAmountMinor(), intent.getCurrency(), intent.getChannelCode());
    }
}
