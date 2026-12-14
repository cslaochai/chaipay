package com.chaipay.settlement.subscription.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.subscription.entity.SubMandate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** 代扣授权仓储。 */
public interface SubMandateRepository extends BaseRepository<SubMandate> {

    /** 按授权号查。 */
    default Optional<SubMandate> findByMandateNo(String mandateNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SubMandate>lambdaQuery()
                .eq(SubMandate::getMandateNo, mandateNo)));
    }

    /** 列表，新的在前。 */
    default List<SubMandate> listRecent(int limit) {
        return selectList(Wrappers.<SubMandate>lambdaQuery()
                .orderByDesc(SubMandate::getId)
                .last("LIMIT " + limit));
    }

    /** 到期该扣的授权：ACTIVE 且 next_charge_at 已到。 */
    default List<SubMandate> findDue(LocalDateTime now, int limit) {
        return selectList(Wrappers.<SubMandate>lambdaQuery()
                .eq(SubMandate::getStatus, "ACTIVE")
                .isNotNull(SubMandate::getNextChargeAt)
                .le(SubMandate::getNextChargeAt, now)
                .orderByAsc(SubMandate::getNextChargeAt)
                .last("LIMIT " + limit));
    }
}