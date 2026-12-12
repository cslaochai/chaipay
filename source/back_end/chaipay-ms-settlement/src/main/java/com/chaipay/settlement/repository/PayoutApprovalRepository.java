package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.PayoutApproval;

import java.util.List;

/**
 * 出款审批记录仓储：只追加，按单据倒序读出整条审批轨迹。
 */
public interface PayoutApprovalRepository extends BaseRepository<PayoutApproval> {

    /** 某张出款单的全部审批动作，按发生顺序。 */
    default List<PayoutApproval> findByPayoutNoOrderByIdAsc(String payoutNo) {
        return selectList(Wrappers.<PayoutApproval>lambdaQuery()
                .eq(PayoutApproval::getPayoutNo, payoutNo)
                .orderByAsc(PayoutApproval::getId));
    }

    /** 最近一次提交动作，用来判断复核人是否等于提交人。 */
    default PayoutApproval findLastApply(String payoutNo) {
        List<PayoutApproval> list = selectList(Wrappers.<PayoutApproval>lambdaQuery()
                .eq(PayoutApproval::getPayoutNo, payoutNo)
                .eq(PayoutApproval::getResult, "APPLY")
                .orderByDesc(PayoutApproval::getId)
                .last("limit 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}