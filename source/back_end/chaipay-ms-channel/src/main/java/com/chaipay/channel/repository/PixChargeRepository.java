package com.chaipay.channel.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.channel.entity.PixCharge;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * PIX 收款单仓储。
 */
public interface PixChargeRepository extends BaseRepository<PixCharge> {

    /** 按收款单号取。 */
    default Optional<PixCharge> findByChargeNo(String chargeNo) {
        return Optional.ofNullable(selectOne(Wrappers.<PixCharge>lambdaQuery()
                .eq(PixCharge::getChargeNo, chargeNo)));
    }

    /** 最近收款单，新单在前。 */
    default List<PixCharge> findRecent(int limit) {
        return selectList(Wrappers.<PixCharge>lambdaQuery()
                .orderByDesc(PixCharge::getId)
                .last("LIMIT " + limit));
    }
}