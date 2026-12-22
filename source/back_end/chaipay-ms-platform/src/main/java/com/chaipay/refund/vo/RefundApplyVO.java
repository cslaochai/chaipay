package com.chaipay.refund.vo;

/**
 * 代客退款申请结果。
 *
 * <p>两种去向：额度内直接退款，退款单已成功；超复核线转资金复核，退款单挂 CREATED 等审批。
 * 前端据此决定提示语，不靠猜 HTTP 状态。
 *
 * @param refundNo        退款单号
 * @param status          退款单状态：SUCCEEDED / CREATED
 * @param pendingApproval 是否转入了审批
 * @param approvalNo      审批工单号，未转审批时为空
 * @param message         给操作人看的一句话
 */
public record RefundApplyVO(String refundNo,
                            String status,
                            boolean pendingApproval,
                            String approvalNo,
                            String message) {
}
