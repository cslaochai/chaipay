package com.chaipay.spi.counterparty;

import java.time.LocalDate;
import java.util.List;

/**
 * 卡组织（Visa、Mastercard、JCB、AMEX，暂不含银联）：授权实时走 ISO 8583，清算走日终文件，拒付走案件生命周期。
 */
public interface CardSchemePort {

    /** 实时授权，返回授权码或拒付码。 */
    Authorization authorize(AuthorizationRequest request);

    /** 拉某日清算文件，落 clearing_batch 与 clearing_item。 */
    void pullClearing(String scheme, LocalDate clearingDate);

    /** 提交拒付举证材料，把案件推到 chargeback_lifecycle 的下一阶段。 */
    DisputeAck submitRepresentment(DisputeSubmission submission);

    record AuthorizationRequest(String merchantNo, String mid, String tid, long amountMinor,
                                String currency, String panToken, String entryMode, String eci) {
    }

    record Authorization(String authCode, String rrn, boolean approved, String declineCode) {
    }

    record DisputeSubmission(String chargebackNo, String reasonCode, List<String> documentRefs) {
    }

    record DisputeAck(String schemeCaseNo, String stage) {
    }
}
