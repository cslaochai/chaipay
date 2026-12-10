package com.chaipay.payment.adapter;

import com.chaipay.payment.entity.PaymentIntent;
import com.chaipay.payment.service.PaymentService;
import com.chaipay.payment.vo.PaymentDetailVO;
import com.chaipay.spi.PaymentProductPort.IntentView;
import com.chaipay.spi.PaymentProductPort;
import org.springframework.stereotype.Component;

/**
 * core-spi 契约的实现：把产品侧的动作翻译成支付核心的调用。
 *
 * <p>产品模块只依赖 core-spi，不 import 任何 com.chaipay.payment.*；支付核心改动
 * 只要这层翻译还成立，产品侧不受影响。
 */
@Component
public class PaymentProductAdapter implements PaymentProductPort {

    private final PaymentService payments;

    public PaymentProductAdapter(PaymentService payments) {
        this.payments = payments;
    }

    /** 产品侧建「待买家付款」单，通道由产品指定，不走通用路由。 */
    @Override
    public IntentView createPending(CreatePendingCommand command) {
        return view(payments.createPending(command.merchantNo(), command.orderNo(), command.amountMinor(),
                command.currency(), command.country(), command.channelCode(), command.paymentMethod()));
    }

    /** 产品侧确认到账，金额必须与建单金额逐分相等。 */
    @Override
    public IntentView confirmPaid(String intentNo, String channelRef, long paidAmountMinor) {
        return view(payments.confirmPaid(intentNo, channelRef, paidAmountMinor));
    }

    /** 关闭未支付的单。 */
    @Override
    public IntentView cancel(String intentNo) {
        return view(payments.cancel(intentNo));
    }

    /** 发起退款。 */
    @Override
    public IntentView refund(String intentNo, long amountMinor, String reason) {
        return view(payments.refund(intentNo, amountMinor, reason));
    }

    /** 查询单据视图。 */
    @Override
    public IntentView view(String intentNo) {
        return view(payments.detail(intentNo));
    }

    /** 把支付详情裁剪成产品侧只需要的最小字段集。 */
    private IntentView view(PaymentDetailVO detail) {
        PaymentIntent intent = detail.intent();
        return new IntentView(intent.getIntentNo(), intent.getStatus().name(), intent.getAmountMinor(),
                intent.getRefundedAmountMinor(), intent.getCurrency(), intent.getChannelCode());
    }
}
