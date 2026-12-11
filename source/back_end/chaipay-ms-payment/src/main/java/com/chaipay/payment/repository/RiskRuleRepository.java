package com.chaipay.payment.repository;

import com.chaipay.payment.entity.RiskRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 风控规则仓储：启用规则按优先级取，列表按规则号与版本倒序。
 */
public interface RiskRuleRepository extends JpaRepository<RiskRule, Long> {

    List<RiskRule> findByEnabledTrueOrderByPriorityAscIdAsc();

    List<RiskRule> findAllByOrderByRuleNoAscVersionDesc();

    List<RiskRule> findByRuleNoOrderByVersionDesc(String ruleNo);
}
