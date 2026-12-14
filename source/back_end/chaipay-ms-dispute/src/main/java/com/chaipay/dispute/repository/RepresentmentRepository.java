package com.chaipay.dispute.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.dispute.entity.Representment;

import java.util.List;

/**
 * 再请款仓储。
 */
public interface RepresentmentRepository extends BaseRepository<Representment> {

    /** 某拒付单的再请款记录。 */
    default List<Representment> findByDisputeNo(String disputeNo) {
        return selectList(Wrappers.<Representment>lambdaQuery()
                .eq(Representment::getDisputeNo, disputeNo)
                .orderByDesc(Representment::getId));
    }
}