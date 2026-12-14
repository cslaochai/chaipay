package com.chaipay.dispute.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.dispute.entity.ChargebackLifecycle;

import java.util.List;
import java.util.Optional;

/**
 * 拒付流程阶段仓储：按拒付单查全部阶段，按阶段查当前未完成的一条。
 */
public interface ChargebackLifecycleRepository extends BaseRepository<ChargebackLifecycle> {

    /** 某拒付单的全部阶段，按建立顺序正序。 */
    default List<ChargebackLifecycle> findByDisputeNo(String disputeNo) {
        return selectList(Wrappers.<ChargebackLifecycle>lambdaQuery()
                .eq(ChargebackLifecycle::getDisputeNo, disputeNo)
                .orderByAsc(ChargebackLifecycle::getId));
    }

    /** 某拒付单当前未完成的阶段。 */
    default Optional<ChargebackLifecycle> findOpenStage(String disputeNo) {
        return Optional.ofNullable(selectOne(Wrappers.<ChargebackLifecycle>lambdaQuery()
                .eq(ChargebackLifecycle::getDisputeNo, disputeNo)
                .isNull(ChargebackLifecycle::getCompletedAt)
                .orderByDesc(ChargebackLifecycle::getId)
                .last("LIMIT 1")));
    }

    /** 过期待处理的阶段，供定时任务扫描。 */
    default List<ChargebackLifecycle> findExpired(int limit) {
        return selectList(Wrappers.<ChargebackLifecycle>lambdaQuery()
                .isNull(ChargebackLifecycle::getCompletedAt)
                .isNotNull(ChargebackLifecycle::getDeadline)
                .lt(ChargebackLifecycle::getDeadline, java.time.LocalDateTime.now())
                .orderByAsc(ChargebackLifecycle::getDeadline)
                .last("LIMIT " + limit));
    }
}