package com.chaipay.merchant.compliance.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.merchant.compliance.entity.AmlScreening;

import java.util.List;

/** 名单筛查仓储。 */
public interface AmlScreeningRepository extends BaseRepository<AmlScreening> {

    /** 某主体的筛查历史。 */
    default List<AmlScreening> listBySubject(String subjectType, String subjectRef) {
        return selectList(Wrappers.<AmlScreening>lambdaQuery()
                .eq(AmlScreening::getSubjectType, subjectType)
                .eq(AmlScreening::getSubjectRef, subjectRef)
                .orderByDesc(AmlScreening::getId));
    }

    /** 最近筛查记录。 */
    default List<AmlScreening> listRecent(String status, int limit) {
        var q = Wrappers.<AmlScreening>lambdaQuery();
        if (status != null && !status.isBlank()) {
            q.eq(AmlScreening::getStatus, status);
        }
        return selectList(q.orderByDesc(AmlScreening::getId).last("LIMIT " + limit));
    }
}