package com.chaipay.settlement.split.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.split.entity.SplitRule;

import java.util.List;
import java.util.Optional;

/** 分账规则仓储。 */
public interface SplitRuleRepository extends BaseRepository<SplitRule> {

    /** 按规则号查。 */
    default Optional<SplitRule> findByRuleNo(String ruleNo) {
        return Optional.ofNullable(selectOne(Wrappers.<SplitRule>lambdaQuery()
                .eq(SplitRule::getRuleNo, ruleNo)));
    }

    /** 商户当前在用的规则。 */
    default Optional<SplitRule> findActiveByMerchant(String merchantNo) {
        return selectList(Wrappers.<SplitRule>lambdaQuery()
                .eq(SplitRule::getMerchantNo, merchantNo)
                .eq(SplitRule::getStatus, "ACTIVE")
                .orderByDesc(SplitRule::getId))
                .stream().findFirst();
    }

    /** 规则列表。 */
    default List<SplitRule> listRecent(int limit) {
        return selectList(Wrappers.<SplitRule>lambdaQuery()
                .orderByDesc(SplitRule::getId)
                .last("LIMIT " + limit));
    }
}