package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.ReconCaseReply;

import java.util.List;

/**
 * 差错工单回复仓储。
 */
public interface ReconCaseReplyRepository extends BaseRepository<ReconCaseReply> {

    /** 某工单的回复，按时间正序，便于从头读。 */
    default List<ReconCaseReply> findByCaseNo(String caseNo) {
        return selectList(Wrappers.<ReconCaseReply>lambdaQuery()
                .eq(ReconCaseReply::getCaseNo, caseNo)
                .orderByAsc(ReconCaseReply::getRepliedAt));
    }

    /** 某工单的回复条数。 */
    default long countByCaseNo(String caseNo) {
        Long total = selectCount(Wrappers.<ReconCaseReply>lambdaQuery()
                .eq(ReconCaseReply::getCaseNo, caseNo));
        return total == null ? 0L : total;
    }
}