package com.chaipay.refund.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.repository.DisputeRepository;
import com.chaipay.settlement.split.entity.SplitRecord;
import com.chaipay.settlement.split.repository.SplitRecordRepository;
import com.chaipay.spi.RefundEligibilityPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 退款前置资金守卫：分账未回退、拒付在途时一律不放行退款。
 *
 * <p>为什么放在 platform 域：ms-payment 不依赖 settlement / dispute（反向依赖），
 * 而 platform 同时依赖三者；退款的创建与复核执行两个入口都收敛到这里，
 * 避免「只在一个 Controller 加校验、其他入口绕过」。
 *
 * <p>本守卫只读状态、不写库、不记账，且必须在任何退款单落库与资金分录之前调用。
 * 状态未知按在途处理——资金边界默认拒绝，不默认放行。
 */
@Service
public class RefundEligibilityGuard implements RefundEligibilityPort {

    /** 在途案件：开案、已举证、预警都还没结案，退款会与拒付扣回打架。 */
    private static final Set<Enums.DisputeStatus> IN_FLIGHT = EnumSet.of(
            Enums.DisputeStatus.WARNING,
            Enums.DisputeStatus.CHARGEBACK_OPENED,
            Enums.DisputeStatus.EVIDENCE_SUBMITTED);

    private final SplitRecordRepository splits;
    private final DisputeRepository disputes;

    public RefundEligibilityGuard(SplitRecordRepository splits, DisputeRepository disputes) {
        this.splits = splits;
        this.disputes = disputes;
    }

    /**
     * 校验一笔交易是否允许退款，不允许时抛业务异常并说明原因。
     *
     * @param intentNo 原支付意图号
     */
    @Override
    public void assertRefundable(String intentNo) {
        if (intentNo == null || intentNo.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "缺少原交易号，无法校验退款资格");
        }

        List<SplitRecord> records = splits.listByIntent(intentNo);
        if (records != null && !records.isEmpty()) {
            long created = records.stream()
                    .filter(r -> "CREATED".equalsIgnoreCase(r.getStatus()))
                    .count();
            throw new BizException(HttpStatus.CONFLICT,
                    "该笔交易存在未回退分账，请先完成分账回退再退款：" + intentNo
                            + "（共 " + records.size() + " 条，待结算 " + created
                            + " 条、已结算 " + (records.size() - created) + " 条）");
        }

        List<Dispute> cases = disputes.findByIntentNoOrderByIdAsc(intentNo);
        if (cases == null) {
            return;
        }
        for (Dispute dispute : cases) {
            Enums.DisputeStatus status = dispute.getStatus();
            if (status == null || IN_FLIGHT.contains(status)) {
                throw new BizException(HttpStatus.CONFLICT,
                        "该笔交易存在在途拒付案件，退款被拦截：" + intentNo
                                + "（案件 " + dispute.getDisputeNo()
                                + "，状态 " + (status == null ? "未知" : status.name()) + "）");
            }
        }
    }
}
