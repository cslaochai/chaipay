package com.chaipay.approval.service;

import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.common.enums.Enums;

/**
 * 审批执行器：一种业务类型一个实现。
 * 提交时负责回查业务单据、生成工单；审批通过时负责真正动业务数据。
 */
public interface ApprovalExecutor {

    /** 本执行器负责的业务类型。 */
    Enums.ApprovalBizType bizType();

    /** 审批这张单需要的权限码，工单落库时一并记下，审批时按单校验。 */
    String approvePerm();

    /**
     * 构造待审批工单：校验单据存在且当前状态允许发起，带出标题、金额、币种。
     *
     * @param command 提交入参
     * @return 未落库的工单
     */
    ApprovalTicket build(SubmitCommand command);

    /**
     * 审批通过后执行真实业务动作，抛异常则整个审批回滚。
     *
     * @param ticket   工单
     * @param approver 审批人
     */
    void execute(ApprovalTicket ticket, String approver);

    /**
     * 工单被驳回或申请人撤回时的收尾动作，默认什么都不做。
     *
     * <p>需要「单据先落库、批了才执行」的业务要在这里把挂起的单据作废，
     * 否则那张单会一直挂在待执行状态，占着额度又永远不会出账。
     *
     * @param ticket 工单
     * @param why    驳回原因或撤回说明
     */
    default void onAbort(ApprovalTicket ticket, String why) {
        // 默认无挂起单据，无需收尾
    }
}
