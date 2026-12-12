package com.chaipay.dispute.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.dispute.entity.Dispute;

import java.util.List;
import java.util.Optional;

/**
 * 拒付案件仓储。
 */
public interface DisputeRepository extends BaseRepository<Dispute> {

    /** 按案件号查询。 */
    default Optional<Dispute> findByDisputeNo(String disputeNo) {
        return Optional.ofNullable(selectOne(Wrappers.<Dispute>lambdaQuery()
                .eq(Dispute::getDisputeNo, disputeNo)));
    }

    /** 查某笔支付下的全部拒付记录，用于「一笔交易只能开一个案件」的校验。 */
    default List<Dispute> findByIntentNoOrderByIdAsc(String intentNo) {
        return selectList(Wrappers.<Dispute>lambdaQuery()
                .eq(Dispute::getIntentNo, intentNo)
                .orderByAsc(Dispute::getId));
    }

    /** 后台列表：新案件排前面。 */
    default List<Dispute> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<Dispute>lambdaQuery().orderByDesc(Dispute::getId));
    }

    /** 商户端列表：只看自己的案件。 */
    default List<Dispute> findByMerchantNoOrderByIdDesc(String merchantNo) {
        return selectList(Wrappers.<Dispute>lambdaQuery()
                .eq(Dispute::getMerchantNo, merchantNo)
                .orderByDesc(Dispute::getId));
    }
}
