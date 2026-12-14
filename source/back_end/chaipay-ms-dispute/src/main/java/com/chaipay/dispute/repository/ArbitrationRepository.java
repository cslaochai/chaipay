package com.chaipay.dispute.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.dispute.entity.Arbitration;

import java.util.List;
import java.util.Optional;

/**
 * 仲裁仓储。
 */
public interface ArbitrationRepository extends BaseRepository<Arbitration> {

    /** 某拒付单的仲裁记录。 */
    default List<Arbitration> findByDisputeNo(String disputeNo) {
        return selectList(Wrappers.<Arbitration>lambdaQuery()
                .eq(Arbitration::getDisputeNo, disputeNo)
                .orderByDesc(Arbitration::getId));
    }

    /** 按仲裁号取。 */
    default Optional<Arbitration> findByArbitrationNo(String arbitrationNo) {
        return Optional.ofNullable(selectOne(Wrappers.<Arbitration>lambdaQuery()
                .eq(Arbitration::getArbitrationNo, arbitrationNo)));
    }
}