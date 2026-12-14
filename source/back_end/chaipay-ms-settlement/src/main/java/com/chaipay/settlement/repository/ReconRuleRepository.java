package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.ReconRule;

import java.util.List;
import java.util.Optional;

/**
 * 对账规则仓储：按范围取启用规则，计费与对账都按「越具体越优先」的顺序用。
 */
public interface ReconRuleRepository extends BaseRepository<ReconRule> {

    /** 全部规则，优先级升序。 */
    default List<ReconRule> findAllByPriorityAsc() {
        return selectList(Wrappers.<ReconRule>lambdaQuery()
                .orderByAsc(ReconRule::getPriority));
    }

    /** 按规则号取。 */
    default Optional<ReconRule> findByRuleNo(String ruleNo) {
        return Optional.ofNullable(selectOne(Wrappers.<ReconRule>lambdaQuery()
                .eq(ReconRule::getRuleNo, ruleNo)));
    }

    /** 某范围的启用规则，数字小的先命中。 */
    default List<ReconRule> findActiveByScope(String scope, String scopeRef) {
        return selectList(Wrappers.<ReconRule>lambdaQuery()
                .eq(ReconRule::getStatus, "ENABLED")
                .and(w -> w.eq(ReconRule::getScope, "GLOBAL")
                        .or(o -> o.eq(ReconRule::getScope, scope).eq(ReconRule::getScopeRef, scopeRef)))
                .orderByAsc(ReconRule::getPriority));
    }
}