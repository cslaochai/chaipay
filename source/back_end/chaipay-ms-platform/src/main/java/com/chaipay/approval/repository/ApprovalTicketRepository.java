package com.chaipay.approval.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.approval.entity.ApprovalTicket;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;

/**
 * 审批工单仓储：按状态与业务类型过滤，待审批的排在最前。
 */
public interface ApprovalTicketRepository extends BaseRepository<ApprovalTicket> {

    /** 待审批数量，顶栏角标与菜单计数用。 */
    default long countWaiting() {
        return selectCount(Wrappers.<ApprovalTicket>lambdaQuery()
                .eq(ApprovalTicket::getStatus, Enums.ApprovalStatus.WAIT_APPROVAL));
    }

    /** 同一业务单据是否已有待审批工单，防重复申请。 */
    default ApprovalTicket findWaiting(Enums.ApprovalBizType bizType, String bizNo) {
        List<ApprovalTicket> list = selectList(Wrappers.<ApprovalTicket>lambdaQuery()
                .eq(ApprovalTicket::getBizType, bizType)
                .eq(ApprovalTicket::getBizNo, bizNo)
                .eq(ApprovalTicket::getStatus, Enums.ApprovalStatus.WAIT_APPROVAL)
                .orderByDesc(ApprovalTicket::getId)
                .last("limit 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 按业务单据查全部工单，倒序。 */
    default List<ApprovalTicket> findByBiz(Enums.ApprovalBizType bizType, String bizNo) {
        return selectList(Wrappers.<ApprovalTicket>lambdaQuery()
                .eq(ApprovalTicket::getBizType, bizType)
                .eq(ApprovalTicket::getBizNo, bizNo)
                .orderByDesc(ApprovalTicket::getId));
    }
}
